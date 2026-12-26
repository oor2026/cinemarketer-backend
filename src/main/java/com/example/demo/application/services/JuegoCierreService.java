package com.example.demo.application.services;

import com.example.demo.application.services.JuegoAdminService.JuegoException;
import com.example.demo.application.services.JuegoParticipanteService.Contacto;
import com.example.demo.application.services.JuegoRankingService.Fila;
import com.example.demo.domain.juego.*;
import com.example.demo.domain.user.User;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Plataforma de juegos (admin): ranking, descalificaciones y ganadores.
 *
 * Flujo del cierre:
 * 1. La campaña cierra sola (CERRADA) al llegar la fecha de cierre.
 * 2. El admin revisa el ranking y, si hace falta, descalifica a alguien.
 * 3. "Proponer ganadores" toma los primeros N como ganadores (N = cantidad de
 *    ganadores de la campaña) y los siguientes como suplentes (PROPUESTO).
 *    Se puede volver a proponer las veces que haga falta.
 * 4. "Publicar ganadores": la campaña pasa a PUBLICADA, los ganadores quedan
 *    NOTIFICADOS con su plazo para reclamar y los suplentes EN_ESPERA.
 * 5. Si un ganador no reclama a tiempo, su premio pasa solo al primer suplente
 *    en espera (tarea programada cada hora). El admin también puede pasarlo a mano.
 */
@Service
public class JuegoCierreService {

    private final JuegoAdminService adminService;
    private final JuegoRankingService rankingService;
    private final JuegoAvisosService avisos;
    private final JuegoCampaniaRepository campaniaRepository;
    private final JuegoGanadorRepository ganadorRepository;
    private final JuegoDescalificacionRepository descalificacionRepository;
    private final JuegoParticipanteService participanteService;

    public JuegoCierreService(JuegoAdminService adminService,
                              JuegoRankingService rankingService,
                              JuegoAvisosService avisos,
                              JuegoCampaniaRepository campaniaRepository,
                              JuegoGanadorRepository ganadorRepository,
                              JuegoDescalificacionRepository descalificacionRepository,
                              JuegoParticipanteService participanteService) {
        this.adminService = adminService;
        this.rankingService = rankingService;
        this.avisos = avisos;
        this.campaniaRepository = campaniaRepository;
        this.ganadorRepository = ganadorRepository;
        this.descalificacionRepository = descalificacionRepository;
        this.participanteService = participanteService;
    }

    // Para el admin: nombre completo y mail, porque tiene que poder contactarlos.
    // conCuenta: false si se anotó sin registro (solo nombre y email).
    public record FilaAdmin(Integer posicion, Long participanteId, String nombre, String email, String avatar,
                            int aciertos, long tiempoMs, int diasJugados, String motivoDescalificacion,
                            boolean conCuenta) {}

    public record GanadorAdmin(Long id, int puesto, Long participanteId, String nombre, String email, String rol,
                               String estado, String motivo, LocalDateTime notificadoAt,
                               LocalDateTime reclamarHasta, boolean conCuenta) {}

    // premiosVacantes: premios que nadie tiene y para los que no queda suplente en espera.
    // siguienteEnRanking: a quién se sumaría como suplente (null si no queda nadie elegible).
    public record Cierre(String estadoCampania, List<FilaAdmin> ranking, List<GanadorAdmin> ganadores,
                         int premiosVacantes, String siguienteEnRanking) {}

    public record DescalificarRequest(Long participanteId, String motivo) {}

    public record MotivoRequest(String motivo) {}

    // ===================================================================
    // Consulta
    // ===================================================================
    @Transactional
    public Cierre cierre(Long campaniaId) {
        JuegoCampania c = adminService.buscar(campaniaId);
        adminService.sincronizarEstado(c);
        List<Fila> filas = rankingService.calcular(c.getId());
        List<JuegoGanador> ganadores = ganadorRepository.findByCampaniaIdOrderByPuestoAsc(c.getId());

        Set<Long> ids = new HashSet<>();
        filas.forEach(f -> ids.add(f.participanteId()));
        ganadores.forEach(g -> ids.add(g.getParticipanteId()));
        Map<Long, JuegoParticipante> participantes = participanteService.participantes(ids);
        Map<Long, User> usuarios = participanteService.usuariosDe(participantes.values());

        List<FilaAdmin> ranking = new ArrayList<>();
        for (Fila f : filas) {
            JuegoParticipante p = participantes.get(f.participanteId());
            User u = usuario(p, usuarios);
            Contacto k = contacto(p, u);
            ranking.add(new FilaAdmin(f.posicion(), f.participanteId(), k.nombre(), k.email(),
                    JuegoRankingService.avatar(u), f.aciertos(), f.tiempoMs(), f.diasJugados(),
                    f.motivoDescalificacion(), k.conCuenta()));
        }
        List<GanadorAdmin> lista = new ArrayList<>();
        for (JuegoGanador g : ganadores) {
            JuegoParticipante p = participantes.get(g.getParticipanteId());
            Contacto k = contacto(p, usuario(p, usuarios));
            lista.add(new GanadorAdmin(g.getId(), g.getPuesto(), g.getParticipanteId(), k.nombre(),
                    k.email(), g.getRol(), g.getEstado(), g.getMotivo(),
                    g.getNotificadoAt(), g.getReclamarHasta(), k.conCuenta()));
        }
        int vacantes = 0;
        String siguiente = null;
        if (JuegoCampania.PUBLICADA.equals(c.getEstado()) && !c.esClasificacion()) {
            vacantes = premiosVacantes(c, ganadores);
            Fila s = siguienteElegible(c, filas, ganadores);
            if (s != null) {
                JuegoParticipante p = participantes.get(s.participanteId());
                siguiente = contacto(p, usuario(p, usuarios)).nombre();
            }
        }
        return new Cierre(c.getEstado(), ranking, lista, vacantes, siguiente);
    }

    // ===================================================================
    // Descalificaciones (hasta publicar los ganadores)
    // ===================================================================
    @Transactional
    public Cierre descalificar(Long campaniaId, DescalificarRequest req, Long adminId) {
        JuegoCampania c = campaniaAntesDePublicar(campaniaId);
        if (req == null || req.participanteId() == null) throw new JuegoException(400, "Falta el participante");
        String motivo = req.motivo() == null ? "" : req.motivo().trim();
        if (motivo.isEmpty()) throw new JuegoException(400, "Escribí el motivo de la descalificación");
        if (motivo.length() > 300) throw new JuegoException(400, "El motivo puede tener hasta 300 caracteres");
        if (descalificacionRepository.findByCampaniaIdAndParticipanteId(c.getId(), req.participanteId()).isEmpty()) {
            JuegoDescalificacion d = new JuegoDescalificacion();
            d.setCampaniaId(c.getId());
            d.setParticipanteId(req.participanteId());
            d.setMotivo(motivo);
            d.setAdminId(adminId);
            d.setCreatedAt(adminService.ahora());
            descalificacionRepository.save(d);
        }
        borrarPropuesta(c); // el ranking cambió: hay que volver a proponer
        return cierre(c.getId());
    }

    @Transactional
    public Cierre rehabilitar(Long campaniaId, Long participanteId) {
        JuegoCampania c = campaniaAntesDePublicar(campaniaId);
        descalificacionRepository.findByCampaniaIdAndParticipanteId(c.getId(), participanteId)
                .ifPresent(descalificacionRepository::delete);
        borrarPropuesta(c);
        return cierre(c.getId());
    }

    // ===================================================================
    // Ganadores
    // ===================================================================
    @Transactional
    public Cierre proponer(Long campaniaId) {
        JuegoCampania c = adminService.buscar(campaniaId);
        adminService.sincronizarEstado(c);
        if (!JuegoCampania.CERRADA.equals(c.getEstado())) {
            throw new JuegoException(409, "Los ganadores se proponen cuando la campaña ya cerró");
        }
        List<Fila> elegibles = rankingService.calcular(c.getId()).stream()
                .filter(f -> elegible(c, f))
                .limit(c.esClasificacion() ? ganadores(c) : ganadores(c) + c.getCantidadSuplentes())
                .toList();
        if (elegibles.isEmpty()) {
            throw new JuegoException(409, c.esTablero() ? "No hay participantes en el ranking" : "No hay participantes con aciertos");
        }

        borrarPropuesta(c);
        LocalDateTime ahora = adminService.ahora();
        int puesto = 1;
        for (Fila f : elegibles) {
            JuegoGanador g = new JuegoGanador();
            g.setCampaniaId(c.getId());
            g.setParticipanteId(f.participanteId());
            g.setPuesto(puesto);
            g.setRol(c.esClasificacion() ? JuegoGanador.CLASIFICADO
                    : puesto <= ganadores(c) ? JuegoGanador.GANADOR : JuegoGanador.SUPLENTE);
            g.setEstado(JuegoGanador.PROPUESTO);
            g.setCreatedAt(ahora);
            ganadorRepository.save(g);
            puesto++;
        }
        return cierre(c.getId());
    }

    @Transactional
    public Cierre publicarGanadores(Long campaniaId) {
        JuegoCampania c = adminService.buscar(campaniaId);
        adminService.sincronizarEstado(c);
        if (!JuegoCampania.CERRADA.equals(c.getEstado())) {
            throw new JuegoException(409, "Solo se publican ganadores de una campaña cerrada");
        }
        List<JuegoGanador> lista = ganadorRepository.findByCampaniaIdOrderByPuestoAsc(c.getId());
        if (lista.isEmpty()) throw new JuegoException(409, "Primero proponé los ganadores");

        LocalDateTime ahora = adminService.ahora();
        for (JuegoGanador g : lista) {
            if (JuegoGanador.CLASIFICADO.equals(g.getRol())) {
                notificarClasificado(c, g, ahora);
            } else if (JuegoGanador.GANADOR.equals(g.getRol())) {
                notificar(c, g, ahora);
            } else {
                g.setEstado(JuegoGanador.EN_ESPERA);
                ganadorRepository.save(g);
            }
        }
        c.setEstado(JuegoCampania.PUBLICADA);
        campaniaRepository.save(c);
        return cierre(c.getId());
    }

    @Transactional
    public Cierre marcarEntregado(Long ganadorId) {
        JuegoGanador g = buscarGanador(ganadorId);
        exigirNoClasificado(g);
        if (!JuegoGanador.NOTIFICADO.equals(g.getEstado()) && !JuegoGanador.RECLAMADO.equals(g.getEstado())) {
            throw new JuegoException(409, "Solo se entrega un premio notificado o reclamado");
        }
        g.setEstado(JuegoGanador.ENTREGADO);
        ganadorRepository.save(g);
        return cierre(g.getCampaniaId());
    }

    // El admin saca al que tiene el premio (no respondió, no cumple las bases...)
    // y el premio pasa al siguiente suplente.
    @Transactional
    public Cierre pasarAlSuplente(Long ganadorId, MotivoRequest req) {
        JuegoGanador g = buscarGanador(ganadorId);
        exigirNoClasificado(g);
        if (!JuegoGanador.NOTIFICADO.equals(g.getEstado()) && !JuegoGanador.RECLAMADO.equals(g.getEstado())) {
            throw new JuegoException(409, "Solo se pasa al suplente el premio de quien lo tiene ahora");
        }
        String motivo = req == null || req.motivo() == null ? "" : req.motivo().trim();
        if (motivo.isEmpty()) throw new JuegoException(400, "Escribí el motivo");
        if (motivo.length() > 300) motivo = motivo.substring(0, 300);
        g.setEstado(JuegoGanador.DESCARTADO);
        g.setMotivo(motivo);
        ganadorRepository.save(g);
        pasarAlSiguiente(adminService.buscar(g.getCampaniaId()), adminService.ahora());
        return cierre(g.getCampaniaId());
    }

    // Con los ganadores ya publicados, suma como suplente al siguiente del ranking que
    // todavía no está en la lista. Si hay un premio vacante (el ganador se descartó o
    // venció y no quedaban suplentes), recibe el aviso en el acto.
    @Transactional
    public Cierre sumarSuplente(Long campaniaId) {
        JuegoCampania c = adminService.buscar(campaniaId);
        adminService.sincronizarEstado(c);
        if (!JuegoCampania.PUBLICADA.equals(c.getEstado())) {
            throw new JuegoException(409, "Solo se suman suplentes con los ganadores ya publicados");
        }
        if (c.esClasificacion()) {
            throw new JuegoException(409, "En una campaña de clasificación no hay suplentes: el sorteo final lo hace el organizador");
        }
        List<JuegoGanador> lista = ganadorRepository.findByCampaniaIdOrderByPuestoAsc(c.getId());
        Fila siguiente = siguienteElegible(c, rankingService.calcular(c.getId()), lista);
        if (siguiente == null) throw new JuegoException(409, "No queda nadie más en el ranking para sumar");
        boolean hayVacante = premiosVacantes(c, lista) > 0;

        LocalDateTime ahora = adminService.ahora();
        JuegoGanador g = new JuegoGanador();
        g.setCampaniaId(c.getId());
        g.setParticipanteId(siguiente.participanteId());
        g.setPuesto(lista.stream().mapToInt(JuegoGanador::getPuesto).max().orElse(0) + 1);
        g.setRol(JuegoGanador.SUPLENTE);
        g.setEstado(JuegoGanador.EN_ESPERA);
        g.setCreatedAt(ahora);
        ganadorRepository.save(g);

        if (hayVacante) pasarAlSiguiente(c, ahora);
        return cierre(c.getId());
    }

    // ===================================================================
    // Tarea programada: estados por fecha y plazos vencidos (cada hora)
    // ===================================================================
    @Scheduled(cron = "0 2 * * * *", zone = "America/Argentina/Buenos_Aires")
    @Transactional
    public void tareaHoraria() {
        for (JuegoCampania c : campaniaRepository.findByEstadoIn(List.of(JuegoCampania.PROGRAMADA, JuegoCampania.ACTIVA))) {
            adminService.sincronizarEstado(c);
        }
        vencerPlazos();
    }

    @Transactional
    public int vencerPlazos() {
        LocalDateTime ahora = adminService.ahora();
        int vencidos = 0;
        for (JuegoGanador g : ganadorRepository.findByEstadoAndReclamarHastaBefore(JuegoGanador.NOTIFICADO, ahora)) {
            g.setEstado(JuegoGanador.VENCIDO);
            g.setMotivo("No reclamó el premio dentro del plazo");
            ganadorRepository.save(g);
            pasarAlSiguiente(adminService.buscar(g.getCampaniaId()), ahora);
            vencidos++;
        }
        return vencidos;
    }

    // ===================================================================
    // Auxiliares
    // ===================================================================

    // Quién puede ganar: en la trivia hace falta al menos un acierto; en el tablero alcanza
    // con estar en el ranking (haber tirado al menos una vez), aunque tenga 0 puntos.
    private static boolean elegible(JuegoCampania c, Fila f) {
        return !f.descalificado() && (c.esTablero() || f.aciertos() > 0);
    }

    private static Fila siguienteElegible(JuegoCampania c, List<Fila> filas, List<JuegoGanador> lista) {
        Set<Long> yaEstan = new HashSet<>();
        lista.forEach(g -> yaEstan.add(g.getParticipanteId()));
        return filas.stream()
                .filter(f -> elegible(c, f) && !yaEstan.contains(f.participanteId()))
                .findFirst()
                .orElse(null);
    }

    // Premios sin nadie que los tenga (notificado, reclamado o entregado) ni suplente en espera.
    private static int premiosVacantes(JuegoCampania c, List<JuegoGanador> lista) {
        long conPremio = lista.stream().filter(g -> JuegoGanador.NOTIFICADO.equals(g.getEstado())
                || JuegoGanador.RECLAMADO.equals(g.getEstado()) || JuegoGanador.ENTREGADO.equals(g.getEstado())).count();
        long enEspera = lista.stream().filter(g -> JuegoGanador.EN_ESPERA.equals(g.getEstado())).count();
        return (int) Math.max(0, ganadores(c) - conPremio - enEspera);
    }
    private void pasarAlSiguiente(JuegoCampania c, LocalDateTime ahora) {
        ganadorRepository.findByCampaniaIdOrderByPuestoAsc(c.getId()).stream()
                .filter(x -> JuegoGanador.EN_ESPERA.equals(x.getEstado()))
                .findFirst()
                .ifPresent(siguiente -> notificar(c, siguiente, ahora));
    }

    private void notificar(JuegoCampania c, JuegoGanador g, LocalDateTime ahora) {
        g.setEstado(JuegoGanador.NOTIFICADO);
        g.setNotificadoAt(ahora);
        g.setReclamarHasta(ahora.plusDays(c.getDiasParaReclamar()));
        ganadorRepository.save(g);
        Contacto k = participanteService.contacto(g.getParticipanteId());
        if (k != null) avisos.premioGanado(c, k, g);
    }

    // Clasificado: queda marcado, sin plazo para reclamar (el sorteo final lo hace el organizador).
    // El mail sale solo si la campaña lo tiene activado.
    private void notificarClasificado(JuegoCampania c, JuegoGanador g, LocalDateTime ahora) {
        g.setEstado(JuegoGanador.NOTIFICADO);
        g.setNotificadoAt(ahora);
        g.setReclamarHasta(null);
        ganadorRepository.save(g);
        if (!Boolean.TRUE.equals(c.getAvisarClasificados())) return;
        Contacto k = participanteService.contacto(g.getParticipanteId());
        if (k != null) avisos.clasificado(c, k, g);
    }

    private static void exigirNoClasificado(JuegoGanador g) {
        if (JuegoGanador.CLASIFICADO.equals(g.getRol())) {
            throw new JuegoException(409, "Los clasificados no tienen premio propio: el sorteo final lo hace el organizador");
        }
    }

    private void borrarPropuesta(JuegoCampania c) {
        for (JuegoGanador g : ganadorRepository.findByCampaniaIdOrderByPuestoAsc(c.getId())) {
            ganadorRepository.delete(g);
        }
        // Se borra ya en la base: si no, al volver a guardar al mismo participante
        // chocaría con la restricción única (campania_id, participante_id).
        ganadorRepository.flush();
    }

    private JuegoCampania campaniaAntesDePublicar(Long campaniaId) {
        JuegoCampania c = adminService.buscar(campaniaId);
        adminService.sincronizarEstado(c);
        if (JuegoCampania.PUBLICADA.equals(c.getEstado()) || JuegoCampania.ARCHIVADA.equals(c.getEstado())) {
            throw new JuegoException(409, "Los ganadores ya se publicaron: el ranking no se puede cambiar");
        }
        if (JuegoCampania.BORRADOR.equals(c.getEstado())) {
            throw new JuegoException(409, "La campaña todavía no se jugó");
        }
        return c;
    }

    private JuegoGanador buscarGanador(Long id) {
        return ganadorRepository.findById(id).orElseThrow(() -> new JuegoException(404, "No existe ese ganador"));
    }

    private static int ganadores(JuegoCampania c) {
        return c.getCantidadGanadores() == null ? 1 : c.getCantidadGanadores();
    }

    private static User usuario(JuegoParticipante p, Map<Long, User> usuarios) {
        return p == null || p.getUserId() == null ? null : usuarios.get(p.getUserId());
    }

    private static Contacto contacto(JuegoParticipante p, User u) {
        if (p == null) return new Contacto("(participante borrado)", null, null, null, false);
        return JuegoParticipanteService.contacto(p, u);
    }
}
