package com.example.demo.application.services;

import com.example.demo.application.services.JuegoAdminService.JuegoException;
import com.example.demo.application.services.JuegoPublicoService.OpcionJuego;
import com.example.demo.application.services.JuegoPublicoService.PreguntaJuego;
import com.example.demo.application.services.JuegoPublicoService.ResponderRequest;
import com.example.demo.application.services.JuegoRankingService.Fila;
import com.example.demo.domain.juego.*;
import com.example.demo.domain.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Juego de tablero (lado público): ver el tablero, tirar el dado y responder
 * las preguntas de los casilleros de pregunta.
 *
 * Reglas:
 * - Se sale del casillero 0 y la meta es el casillero N. El tablero es el mismo para todos.
 * - Cada día hay un cupo de tiros (como la tanda diaria de la trivia). Los que
 *   no se usan ese día se pierden. Los tiros extra de "Tirá de nuevo" no
 *   descuentan del cupo y se pueden usar otro día.
 * - El dado lo tira el servidor (1 a 6). Si se pasa de la meta, queda en la meta.
 * - El efecto del casillero se aplica una sola vez: si "Avanza" deja al
 *   jugador en otro especial, ese segundo no se aplica.
 * - Pregunta: mientras esté en pantalla no se puede tirar. El tiempo lo mide
 *   el servidor, igual que en la trivia. Si acierta suma los puntos del
 *   casillero; si se equivoca o se le acaba el tiempo, no pasa nada.
 * - Al llegar a la meta suma el bonus y su partida termina.
 * - Los casilleros especiales están tapados: cada jugador solo ve los que ya
 *   descubrió (en los que cayó con el dado). El resto ni viaja al navegador.
 * - Si la campaña tiene personajes, el jugador elige uno antes del primer
 *   tiro y queda fijo.
 * - La partida de cada día se guarda en juego_intentos (aciertos = puntos
 *   del día), así la landing sabe si "hoy" ya jugó, igual que en la trivia.
 */
@Service
public class JuegoTableroService {

    private final JuegoAdminService adminService;
    private final JuegoPublicoService publicoService;
    private final JuegoRankingService rankingService;
    private final JuegoTableroConfigRepository configRepository;
    private final JuegoTableroCasilleroRepository casilleroRepository;
    private final JuegoTableroEstadoRepository estadoRepository;
    private final JuegoTableroTiroRepository tiroRepository;
    private final JuegoIntentoRepository intentoRepository;
    private final JuegoRespuestaRepository respuestaRepository;
    private final JuegoPreguntaRepository preguntaRepository;
    private final JuegoDescalificacionRepository descalificacionRepository;
    private final JuegoTableroPersonajeRepository personajeRepository;

    private Random dado = new SecureRandom();

    public JuegoTableroService(JuegoAdminService adminService,
                               JuegoPublicoService publicoService,
                               JuegoRankingService rankingService,
                               JuegoTableroConfigRepository configRepository,
                               JuegoTableroCasilleroRepository casilleroRepository,
                               JuegoTableroEstadoRepository estadoRepository,
                               JuegoTableroTiroRepository tiroRepository,
                               JuegoIntentoRepository intentoRepository,
                               JuegoRespuestaRepository respuestaRepository,
                               JuegoPreguntaRepository preguntaRepository,
                               JuegoDescalificacionRepository descalificacionRepository,
                               JuegoTableroPersonajeRepository personajeRepository) {
        this.adminService = adminService;
        this.publicoService = publicoService;
        this.rankingService = rankingService;
        this.configRepository = configRepository;
        this.casilleroRepository = casilleroRepository;
        this.estadoRepository = estadoRepository;
        this.tiroRepository = tiroRepository;
        this.intentoRepository = intentoRepository;
        this.respuestaRepository = respuestaRepository;
        this.preguntaRepository = preguntaRepository;
        this.descalificacionRepository = descalificacionRepository;
        this.personajeRepository = personajeRepository;
    }

    // Solo para pruebas: un dado con resultados conocidos.
    void usarDado(Random random) { this.dado = random; }

    // ===================================================================
    // Lo que viaja al navegador
    // ===================================================================
    public record CasilleroPublico(int posicion, String tipo, int valor) {}

    public record PersonajePublico(Long id, String nombre, String imagenUrl) {}

    public record ElegirPersonajeRequest(Long personajeId) {}

    public record MiTablero(int posicion, int puntos, int tirosHoy, int tirosRestantesHoy, int tirosExtra,
                            boolean meta, Integer posicionRanking, boolean descalificado,
                            PreguntaJuego preguntaPendiente, Long personajeId) {}

    // descubiertos = los casilleros en los que este jugador ya cayó con el dado (especiales o comunes).
    // conPreguntas = si el tablero tiene algún casillero de pregunta (para los textos de la landing).
    // especiales = solo los especiales entre esos (los demás están tapados y no viajan).
    public record TableroVista(int casilleros, int tirosPorDia, int bonusMeta, int segundosPorPregunta,
                               String imagenUrl, String sonidoAciertoUrl, String sonidoErrorUrl,
                               String sonidoFondoUrl, List<CasilleroPublico> especiales, MiTablero yo,
                               String tema, String fondoColor, String acentoColor, String fondoImagenUrl,
                               String salidaImagenUrl, String metaImagenUrl, List<PersonajePublico> personajes,
                               List<Integer> descubiertos, boolean conPreguntas) {}

    public record TiroResultado(int dado, int desde, int caeEn, int hasta, String tipoCasillero,
                                int valorCasillero, int puntosTiro, boolean meta, boolean ganoTiroExtra,
                                PreguntaJuego pregunta, MiTablero yo) {}

    public record RespuestaTablero(boolean correcta, boolean fueraDeTiempo, int puntosGanados, MiTablero yo) {}

    // ===================================================================
    // Ver el tablero
    // ===================================================================
    @Transactional
    public TableroVista tablero(String slug, User usuario, String token) {
        JuegoCampania c = campaniaTablero(slug);
        JuegoTableroConfig cfg = config(c);
        LocalDateTime ahora = adminService.ahora();
        JuegoParticipante yo = publicoService.jugadorOpcional(c, usuario, token);

        // Tapados: solo viajan los casilleros en los que este jugador ya cayó.
        List<CasilleroPublico> especiales = List.of();
        Set<Integer> descubiertos = new TreeSet<>();
        MiTablero mio = null;
        if (yo != null) {
            descubiertos = descubiertos(c.getId(), yo.getId());
            Set<Integer> vistos = descubiertos;
            especiales = casilleroRepository.findByCampaniaIdOrderByPosicionAsc(c.getId()).stream()
                    .filter(x -> vistos.contains(x.getPosicion()))
                    .map(x -> new CasilleroPublico(x.getPosicion(), x.getTipo(), x.getValor()))
                    .toList();
            JuegoTableroEstado estado = estadoRepository.findByCampaniaIdAndParticipanteId(c.getId(), yo.getId()).orElse(null);
            if (estado != null && estado.getRespuestaPendienteId() != null) vencerSiCorresponde(c, cfg, estado, ahora);
            mio = miTablero(c, cfg, yo.getId(), estado, ahora);
        }
        List<PersonajePublico> personajes = personajeRepository.findByCampaniaIdOrderByOrdenAscIdAsc(c.getId()).stream()
                .map(p -> new PersonajePublico(p.getId(), p.getNombre(), p.getImagenUrl()))
                .toList();
        return new TableroVista(cfg.getCasilleros(), cfg.getTirosPorDia(), cfg.getBonusMeta(), c.getSegundosPorPregunta(),
                cfg.getImagenUrl(), cfg.getSonidoAciertoUrl(), cfg.getSonidoErrorUrl(), cfg.getSonidoFondoUrl(),
                especiales, mio, cfg.getTema(), cfg.getFondoColor(), cfg.getAcentoColor(), cfg.getFondoImagenUrl(),
                cfg.getSalidaImagenUrl(), cfg.getMetaImagenUrl(), personajes, new ArrayList<>(descubiertos),
                casilleroRepository.countByCampaniaIdAndTipo(c.getId(), JuegoTableroCasillero.PREGUNTA) > 0);
    }

    // ===================================================================
    // Elegir personaje (una sola vez, antes del primer tiro)
    // ===================================================================
    @Transactional
    public MiTablero elegirPersonaje(String slug, User usuario, String token, ElegirPersonajeRequest req) {
        if (req == null || req.personajeId() == null) throw new JuegoException(400, "Elegí un personaje");
        JuegoCampania c = campaniaTablero(slug);
        publicoService.exigirEnJuego(c);
        JuegoParticipante yo = publicoService.jugador(c, usuario, token, true);
        publicoService.exigirNoDescalificado(c, yo);
        JuegoTableroConfig cfg = config(c);
        LocalDateTime ahora = adminService.ahora();
        JuegoTableroPersonaje personaje = personajeRepository.findByIdAndCampaniaId(req.personajeId(), c.getId())
                .orElseThrow(() -> new JuegoException(404, "Ese personaje no existe. Recargá la página."));

        JuegoTableroEstado estado = estadoBloqueado(c, yo, ahora);
        if (estado.getPersonajeId() != null) throw new JuegoException(409, "Ya elegiste tu personaje: no se puede cambiar");
        estado.setPersonajeId(personaje.getId());
        estadoRepository.save(estado);
        return miTablero(c, cfg, yo.getId(), estado, ahora);
    }

    // ===================================================================
    // Tirar el dado
    // ===================================================================
    @Transactional
    public TiroResultado tirar(String slug, User usuario, String token) {
        JuegoCampania c = campaniaTablero(slug);
        publicoService.exigirEnJuego(c);
        JuegoParticipante yo = publicoService.jugador(c, usuario, token, true);
        publicoService.exigirNoDescalificado(c, yo);
        JuegoTableroConfig cfg = config(c);
        LocalDateTime ahora = adminService.ahora();
        int meta = cfg.getCasilleros();

        JuegoTableroEstado estado = estadoBloqueado(c, yo, ahora);
        if (estado.getPersonajeId() == null && personajeRepository.countByCampaniaId(c.getId()) > 0) {
            throw new JuegoException(409, "Primero elegí tu personaje");
        }
        if (estado.llegoALaMeta()) throw new JuegoException(409, "Ya llegaste a la meta: tu partida terminó");
        if (estado.getRespuestaPendienteId() != null) {
            vencerSiCorresponde(c, cfg, estado, ahora);
            if (estado.getRespuestaPendienteId() != null) throw new JuegoException(409, "Primero respondé la pregunta");
        }

        JuegoIntento intento = intentoDeHoy(c, yo.getId(), ahora);
        boolean extra = estado.getTirosExtra() > 0;
        if (!extra && tiroRepository.countByIntentoIdAndExtraFalse(intento.getId()) >= cfg.getTirosPorDia()) {
            throw new JuegoException(409, "Ya usaste tus " + cfg.getTirosPorDia() + " tiros de hoy. Volvé mañana.");
        }

        // El tiro
        int valorDado = dado.nextInt(TableroReglas.CARAS_DADO) + 1;
        int desde = estado.getPosicion();
        int caeEn = TableroReglas.mover(desde, valorDado, meta);

        JuegoTableroCasillero especial = caeEn == meta ? null : casilleroEn(c.getId(), caeEn);
        String tipo = especial == null ? null : especial.getTipo();
        int valor = especial == null ? 0 : especial.getValor();
        TableroReglas.Efecto efecto = TableroReglas.efecto(caeEn, meta, tipo, valor);
        int hasta = efecto.hasta();

        int puntosAntes = estado.getPuntos();
        int puntos = TableroReglas.puntosDespues(puntosAntes, efecto.deltaPuntosPedido());
        boolean llego = hasta == meta;
        if (llego) puntos += cfg.getBonusMeta();
        int puntosTiro = puntos - puntosAntes;

        // Consumir el tiro: primero los extra; si no, uno del cupo del día.
        if (extra) estado.setTirosExtra(estado.getTirosExtra() - 1);
        else estado.setTiros(estado.getTiros() + 1);
        if (efecto.tiroExtra()) estado.setTirosExtra(estado.getTirosExtra() + 1);

        estado.setPosicion(hasta);
        estado.setPuntos(puntos);
        if (llego) estado.setMetaAt(ahora);

        JuegoTableroTiro tiro = new JuegoTableroTiro();
        tiro.setCampaniaId(c.getId());
        tiro.setParticipanteId(yo.getId());
        tiro.setIntentoId(intento.getId());
        tiro.setNumero((int) tiroRepository.countByCampaniaIdAndParticipanteId(c.getId(), yo.getId()) + 1);
        tiro.setExtra(extra);
        tiro.setDado(valorDado);
        tiro.setDesde(desde);
        tiro.setCaeEn(caeEn);
        tiro.setHasta(hasta);
        tiro.setTipoCasillero(tipo);
        tiro.setValorCasillero(especial == null ? null : valor);
        tiro.setPuntos(puntosTiro);
        tiro.setMeta(llego);
        tiro.setCreatedAt(ahora);

        PreguntaJuego pregunta = null;
        if (efecto.pregunta() && !llego) {
            JuegoRespuesta r = entregarPregunta(c, yo.getId(), intento, ahora);
            if (r != null) {
                tiro.setRespuestaId(r.getId());
                estado.setRespuestaPendienteId(r.getId());
                pregunta = armar(c, r, preguntaRepository.findById(r.getPreguntaId()).orElseThrow(), ahora);
            }
        }
        tiroRepository.save(tiro);

        intento.setAciertos(intento.getAciertos() + puntosTiro);
        cerrarDiaSiTermino(cfg, estado, intento, ahora);
        intentoRepository.save(intento);
        estadoRepository.save(estado);

        return new TiroResultado(valorDado, desde, caeEn, hasta, tipo, valor, puntosTiro, llego,
                efecto.tiroExtra(), pregunta, miTablero(c, cfg, yo.getId(), estado, ahora));
    }

    // ===================================================================
    // Responder la pregunta de un casillero
    // ===================================================================
    @Transactional
    public RespuestaTablero responder(String slug, User usuario, String token, ResponderRequest req) {
        if (req == null || req.preguntaId() == null) throw new JuegoException(400, "Falta la pregunta");
        JuegoCampania c = campaniaTablero(slug);
        LocalDateTime ahora = adminService.ahora();
        if (ahora.isAfter(c.getCierre().plus(Duration.ofMillis(JuegoPublicoService.GRACIA_MS)))) {
            throw new JuegoException(409, "La campaña ya cerró");
        }
        JuegoParticipante yo = publicoService.jugador(c, usuario, token, false);
        JuegoTableroConfig cfg = config(c);
        JuegoTableroEstado estado = estadoRepository.bloquear(c.getId(), yo.getId())
                .orElseThrow(() -> new JuegoException(409, "No tenés ninguna pregunta pendiente"));
        if (estado.getRespuestaPendienteId() == null) throw new JuegoException(409, "No tenés ninguna pregunta pendiente");

        JuegoRespuesta pendiente = respuestaRepository.findById(estado.getRespuestaPendienteId())
                .orElseThrow(() -> new JuegoException(409, "No tenés ninguna pregunta pendiente"));
        if (!pendiente.getPreguntaId().equals(req.preguntaId())) throw new JuegoException(409, "Esa no es tu pregunta. Recargá la página.");
        JuegoPregunta pregunta = preguntaRepository.findById(pendiente.getPreguntaId())
                .orElseThrow(() -> new JuegoException(404, "No existe la pregunta"));

        long limite = c.getSegundosPorPregunta() * 1000L;
        long transcurrido = Duration.between(pendiente.getEntregadaAt(), ahora).toMillis();
        boolean fueraDeTiempo = transcurrido > limite + JuegoPublicoService.GRACIA_MS;
        Integer opcion = fueraDeTiempo ? null : req.opcion();
        boolean correcta = opcion != null && opcion.equals(pregunta.getIndiceCorrecta());
        long tiempo = Math.max(0, Math.min(transcurrido, limite));
        if (respuestaRepository.marcarRespondida(pendiente.getId(), ahora, opcion, correcta, tiempo) == 0) {
            throw new JuegoException(409, "Esa pregunta ya fue respondida");
        }

        JuegoTableroTiro tiro = tiroRepository.findByRespuestaId(pendiente.getId()).orElse(null);
        JuegoIntento intento = intentoRepository.findById(pendiente.getIntentoId()).orElse(null);
        int ganados = 0;
        if (correcta && tiro != null && tiro.getValorCasillero() != null) {
            ganados = tiro.getValorCasillero();
            estado.setPuntos(estado.getPuntos() + ganados);
            tiro.setPuntos(tiro.getPuntos() + ganados);
            tiroRepository.save(tiro);
            if (intento != null) intento.setAciertos(intento.getAciertos() + ganados);
        }
        estado.setRespuestaPendienteId(null);
        if (intento != null) {
            cerrarDiaSiTermino(cfg, estado, intento, ahora);
            intentoRepository.save(intento);
        }
        estadoRepository.save(estado);
        return new RespuestaTablero(correcta, fueraDeTiempo, ganados, miTablero(c, cfg, yo.getId(), estado, ahora));
    }

    // ===================================================================
    // Auxiliares
    // ===================================================================
    private JuegoCampania campaniaTablero(String slug) {
        JuegoCampania c = publicoService.buscarVisible(slug);
        if (!c.esTablero()) throw new JuegoException(404, "Esta actividad no es un tablero");
        return c;
    }

    private JuegoTableroConfig config(JuegoCampania c) {
        return configRepository.findById(c.getId())
                .orElseThrow(() -> new JuegoException(409, "El tablero todavía no está configurado"));
    }

    private JuegoTableroCasillero casilleroEn(Long campaniaId, int posicion) {
        return casilleroRepository.findByCampaniaIdOrderByPosicionAsc(campaniaId).stream()
                .filter(x -> x.getPosicion() == posicion)
                .findFirst().orElse(null);
    }

    // El estado del jugador, bloqueado para esta transacción. Si es su primer tiro, se crea.
    private JuegoTableroEstado estadoBloqueado(JuegoCampania c, JuegoParticipante yo, LocalDateTime ahora) {
        Optional<JuegoTableroEstado> existente = estadoRepository.bloquear(c.getId(), yo.getId());
        if (existente.isPresent()) return existente.get();
        JuegoTableroEstado nuevo = new JuegoTableroEstado();
        nuevo.setCampaniaId(c.getId());
        nuevo.setParticipanteId(yo.getId());
        nuevo.setCreatedAt(ahora);
        try {
            estadoRepository.saveAndFlush(nuevo);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new JuegoException(409, "Ya estás jugando en otra pestaña. Recargá la página.");
        }
        return estadoRepository.bloquear(c.getId(), yo.getId()).orElse(nuevo);
    }

    // Los casilleros en los que el jugador ya cayó con el dado (no cuenta adonde lo llevó
    // "Avanza" o "Retrocede", porque ese casillero no se aplica). La meta no se tapa.
    private Set<Integer> descubiertos(Long campaniaId, Long participanteId) {
        Set<Integer> s = new TreeSet<>();
        for (JuegoTableroTiro t : tiroRepository.findByCampaniaIdAndParticipanteIdOrderByNumeroAsc(campaniaId, participanteId)) {
            if (!Boolean.TRUE.equals(t.getMeta()) || t.getTipoCasillero() != null) s.add(t.getCaeEn());
        }
        return s;
    }

    private JuegoIntento intentoDeHoy(JuegoCampania c, Long participanteId, LocalDateTime ahora) {
        LocalDate hoy = ahora.toLocalDate();
        return intentoRepository.findByCampaniaIdAndParticipanteIdAndDia(c.getId(), participanteId, hoy)
                .orElseGet(() -> {
                    JuegoIntento i = new JuegoIntento();
                    i.setCampaniaId(c.getId());
                    i.setParticipanteId(participanteId);
                    i.setDia(hoy);
                    i.setIniciadoAt(ahora);
                    i.setAciertos(0);
                    i.setTiempoTotalMs(0L);
                    return intentoRepository.saveAndFlush(i);
                });
    }

    // La partida del día termina cuando llegó a la meta, o cuando no le quedan
    // tiros (ni del cupo ni extra) y no tiene una pregunta en pantalla.
    private void cerrarDiaSiTermino(JuegoTableroConfig cfg, JuegoTableroEstado estado, JuegoIntento intento,
                                    LocalDateTime ahora) {
        if (intento.getTerminadoAt() != null) return;
        boolean sinTiros = estado.getTirosExtra() == 0
                && tiroRepository.countByIntentoIdAndExtraFalse(intento.getId()) >= cfg.getTirosPorDia();
        if (estado.llegoALaMeta() || (sinTiros && estado.getRespuestaPendienteId() == null)) {
            intento.setTerminadoAt(ahora);
        }
    }

    // Si la pregunta en pantalla ya se quedó sin tiempo, cuenta como no respondida.
    private void vencerSiCorresponde(JuegoCampania c, JuegoTableroConfig cfg, JuegoTableroEstado estado,
                                     LocalDateTime ahora) {
        JuegoRespuesta r = respuestaRepository.findById(estado.getRespuestaPendienteId()).orElse(null);
        long limite = c.getSegundosPorPregunta() * 1000L;
        if (r != null && r.getRespondidaAt() == null
                && Duration.between(r.getEntregadaAt(), ahora).toMillis() <= limite + JuegoPublicoService.GRACIA_MS) {
            return; // todavía está a tiempo
        }
        if (r != null && r.getRespondidaAt() == null) {
            respuestaRepository.marcarRespondida(r.getId(), ahora, null, false, limite);
        }
        estado.setRespuestaPendienteId(null);
        estadoRepository.save(estado);
        if (r != null) {
            intentoRepository.findById(r.getIntentoId()).ifPresent(i -> {
                cerrarDiaSiTermino(cfg, estado, i, ahora);
                intentoRepository.save(i);
            });
        }
    }

    /**
     * Elige una pregunta del banco de la campaña que este jugador todavía no
     * haya visto. Si ya vio todas, repite alguna (que no haya salido hoy).
     * Si no hay ninguna posible, el casillero se comporta como común (null).
     */
    private JuegoRespuesta entregarPregunta(JuegoCampania c, Long participanteId, JuegoIntento intento,
                                           LocalDateTime ahora) {
        List<JuegoPregunta> banco = preguntaRepository.findByCampaniaIdOrderByDiaAsignadoAscOrdenEnDiaAscIdAsc(c.getId());
        if (banco.isEmpty()) return null;
        Set<Long> vistas = new HashSet<>(respuestaRepository.preguntasVistas(c.getId(), participanteId));
        List<JuegoRespuesta> deHoy = respuestaRepository.findByIntentoIdOrderByOrdenAsc(intento.getId());
        Set<Long> hoy = new HashSet<>();
        deHoy.forEach(r -> hoy.add(r.getPreguntaId()));

        List<JuegoPregunta> candidatas = banco.stream().filter(p -> !vistas.contains(p.getId())).toList();
        if (candidatas.isEmpty()) candidatas = banco.stream().filter(p -> !hoy.contains(p.getId())).toList();
        if (candidatas.isEmpty()) return null;

        JuegoPregunta elegida = candidatas.get(dado.nextInt(candidatas.size()));
        JuegoRespuesta r = new JuegoRespuesta();
        r.setIntentoId(intento.getId());
        r.setPreguntaId(elegida.getId());
        r.setOrden(deHoy.size() + 1);
        r.setEntregadaAt(ahora);
        r.setCorrecta(false);
        return respuestaRepository.save(r);
    }

    // La pregunta sin la correcta, con las opciones mezcladas (cada opción conserva su número original).
    private PreguntaJuego armar(JuegoCampania c, JuegoRespuesta r, JuegoPregunta p, LocalDateTime ahora) {
        long limite = c.getSegundosPorPregunta() * 1000L;
        long restante = limite - Duration.between(r.getEntregadaAt(), ahora).toMillis();
        List<OpcionJuego> opciones = new ArrayList<>();
        List<String> textos = p.opciones();
        for (int i = 0; i < textos.size(); i++) opciones.add(new OpcionJuego(i + 1, textos.get(i)));
        Collections.shuffle(opciones, new Random(r.getId() * 31L + p.getId()));
        return new PreguntaJuego(p.getId(), 1, 1, p.getTexto(), p.getImagenUrl(), opciones,
                c.getSegundosPorPregunta(), Math.max(0, restante));
    }

    private MiTablero miTablero(JuegoCampania c, JuegoTableroConfig cfg, Long participanteId,
                                JuegoTableroEstado estado, LocalDateTime ahora) {
        boolean descalificado = descalificacionRepository
                .findByCampaniaIdAndParticipanteId(c.getId(), participanteId).isPresent();
        int usadosHoy = intentoRepository.findByCampaniaIdAndParticipanteIdAndDia(c.getId(), participanteId, ahora.toLocalDate())
                .map(i -> (int) tiroRepository.countByIntentoIdAndExtraFalse(i.getId()))
                .orElse(0);
        boolean meta = estado != null && estado.llegoALaMeta();
        int restantes = meta ? 0 : Math.max(0, cfg.getTirosPorDia() - usadosHoy);

        Integer posicion = null;
        if (estado != null) {
            List<Fila> filas = rankingService.calcular(c.getId());
            posicion = filas.stream().filter(f -> f.participanteId().equals(participanteId))
                    .map(Fila::posicion).findFirst().orElse(null);
        }

        PreguntaJuego pendiente = null;
        if (estado != null && estado.getRespuestaPendienteId() != null) {
            JuegoRespuesta r = respuestaRepository.findById(estado.getRespuestaPendienteId()).orElse(null);
            if (r != null) {
                JuegoPregunta p = preguntaRepository.findById(r.getPreguntaId()).orElse(null);
                if (p != null) pendiente = armar(c, r, p, ahora);
            }
        }
        return new MiTablero(estado == null ? 0 : estado.getPosicion(), estado == null ? 0 : estado.getPuntos(),
                usadosHoy, restantes, estado == null ? 0 : estado.getTirosExtra(), meta, posicion,
                descalificado, pendiente, estado == null ? null : estado.getPersonajeId());
    }
}
