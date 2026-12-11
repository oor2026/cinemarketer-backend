package com.example.demo.application.services;

import com.example.demo.application.dtos.CredencialVerificacionDto;
import com.example.demo.domain.cinema.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;

/** Registra visitas cuando la puerta de un cine escanea la credencial de una persona. */
@Service
public class VisitaService {

    /** Una función entre las que el boletero puede elegir. */
    public record Opcion(Long id, String pelicula, String horario) {}

    /** Un premio pendiente de entrega que la persona tiene en este cine. */
    public record CanjeOpcion(Long id, String premio) {}

    public record Resultado(String estado, String mensaje, String nombre, String fotoUrl,
                            String pelicula, String horario, Long visitasEnElCine, List<Opcion> opciones,
                            List<CanjeOpcion> canjes) {
        /** Forma corta: sin canjes. Es la que usa el resto del código. */
        public Resultado(String estado, String mensaje, String nombre, String fotoUrl,
                         String pelicula, String horario, Long visitasEnElCine, List<Opcion> opciones) {
            this(estado, mensaje, nombre, fotoUrl, pelicula, horario, visitasEnElCine, opciones, null);
        }
    }

    private final CinemaRepository cinemaRepo;
    private final ManualScreeningRepository screeningRepo;
    private final CinemaVisitRepository visitRepo;
    private final CredencialService credencialService;
    private final VisitaAvisos visitaAvisos;
    private final PremiosVisitasService premiosService;
    private final long antesSeg;
    private final long despuesSeg;
    private final Clock reloj = Clock.system(ZoneId.of("America/Argentina/Buenos_Aires"));

    public VisitaService(CinemaRepository cinemaRepo, ManualScreeningRepository screeningRepo,
                         CinemaVisitRepository visitRepo, CredencialService credencialService,
                         VisitaAvisos visitaAvisos, PremiosVisitasService premiosService,
                         @Value("${visitas.ventana-antes-min:30}") int antesMin,
                         @Value("${visitas.ventana-despues-min:30}") int despuesMin) {
        this.cinemaRepo = cinemaRepo;
        this.screeningRepo = screeningRepo;
        this.visitRepo = visitRepo;
        this.credencialService = credencialService;
        this.visitaAvisos = visitaAvisos;
        this.premiosService = premiosService;
        this.antesSeg = Math.max(0, antesMin) * 60L;
        this.despuesSeg = Math.max(0, despuesMin) * 60L;
    }

    private static Resultado sin(String estado, String mensaje) {
        return new Resultado(estado, mensaje, null, null, null, null, null, null);
    }

    /** Funciones de ESTE cine cuya hora de inicio está dentro de la ventana, ordenadas por horario. */
    private List<ManualScreening> funcionesEnVentana(Cinema cine, LocalDateTime ahora) {
        List<ManualScreening> r = new ArrayList<>();
        // Se miran también ayer y mañana por las funciones de la madrugada.
        for (LocalDate dia : List.of(ahora.toLocalDate().minusDays(1), ahora.toLocalDate(), ahora.toLocalDate().plusDays(1))) {
            for (ManualScreening s : screeningRepo.findActivasDelDia(cine.getId(), dia)) {
                if (!s.getMovie().isActive()) continue;
                long seg = Duration.between(ahora, LocalDateTime.of(s.getScreeningDate(), s.getScreeningTime())).getSeconds();
                if (seg > antesSeg || seg < -despuesSeg) continue;
                r.add(s);
            }
        }
        r.sort(Comparator.comparing(s -> LocalDateTime.of(s.getScreeningDate(), s.getScreeningTime())));
        return r;
    }

    /** Registra la visita (flujo de siempre, sin canje). */
    public Resultado registrarEn(Cinema cine, String token, Long screeningId, Long staffId) {
        return registrarEn(cine, token, screeningId, staffId, null, false);
    }

    /**
     * Registra la visita o entrega un premio, en el cine de la cuenta del personal que escanea (staffId).
     * Si la persona tiene premios pendientes en este cine y todavía no se eligió qué hacer, devuelve ELEGIR_ACCION.
     * canjeId != null: entrega ese premio (no suma visita). soloVisita = true: registra la visita aunque haya premios.
     * screeningId es opcional: si hay una sola función en ventana se toma directo; si hay varias, ELEGIR_FUNCION.
     * La función elegida y el canje siempre se validan contra este cine.
     */
    public Resultado registrarEn(Cinema cine, String token, Long screeningId, Long staffId,
                                 Long canjeId, boolean soloVisita) {
        CredencialVerificacionDto v = credencialService.verificar(token);
        if (!"VALIDA".equals(v.estado())) return sin(v.estado(), v.mensaje());
        Long userId = credencialService.idDelToken(token).orElse(null);
        if (userId == null) return sin("INVALIDA", "Este código no corresponde a una credencial de Cinemarketer.");

        List<ManualScreening> enVentana = funcionesEnVentana(cine, LocalDateTime.now(reloj));
        if (enVentana.isEmpty()) {
            return new Resultado("SIN_FUNCION", "No hay una función de este cine en este horario.",
                    v.nombre(), v.fotoUrl(), null, null, null, null);
        }

        // Con premios pendientes en este cine, el boletero decide si entrega el premio o registra la visita.
        List<CinemaRedemption> pendientes = premiosService.pendientes(userId, cine.getId());
        if (canjeId == null && !soloVisita && !pendientes.isEmpty()) {
            List<CanjeOpcion> canjes = pendientes.stream().map(c -> new CanjeOpcion(c.getId(), c.getPrizeName())).toList();
            return new Resultado("ELEGIR_ACCION", "Esta persona tiene un premio para retirar.",
                    v.nombre(), v.fotoUrl(), null, null, null, null, canjes);
        }
        CinemaRedemption canje = null;
        if (canjeId != null) {
            canje = pendientes.stream().filter(c -> c.getId().equals(canjeId)).findFirst().orElse(null);
            if (canje == null) {
                return new Resultado("CANJE_INVALIDO", "Ese canje ya no está pendiente. Volvé a escanear.",
                        v.nombre(), v.fotoUrl(), null, null, null, null);
            }
        }

        ManualScreening elegida;
        if (screeningId != null) {
            elegida = enVentana.stream().filter(s -> s.getId().equals(screeningId)).findFirst().orElse(null);
            if (elegida == null) {
                return new Resultado("FUNCION_INVALIDA", "Esa función ya no está disponible para registrar. Volvé a escanear.",
                        v.nombre(), v.fotoUrl(), null, null, null, null);
            }
        } else if (enVentana.size() == 1) {
            elegida = enVentana.get(0);
        } else {
            List<Opcion> opciones = enVentana.stream()
                    .map(s -> new Opcion(s.getId(), s.getMovie().getTitle(), s.getScreeningTime().toString().substring(0, 5)))
                    .toList();
            return new Resultado("ELEGIR_FUNCION", "Elegí a qué función entra la persona.",
                    v.nombre(), v.fotoUrl(), null, null, null, opciones);
        }

        String pelicula = elegida.getMovie().getTitle();
        String horario = elegida.getScreeningTime().toString().substring(0, 5);

        // Entrega del premio: la entrada de regalo no suma visita.
        if (canje != null) {
            try {
                premiosService.entregar(userId, canje.getId(), cine.getId(), staffId, elegida.getId());
            } catch (IllegalStateException e) {
                return new Resultado("CANJE_INVALIDO", e.getMessage(), v.nombre(), v.fotoUrl(), null, null, null, null);
            }
            return new Resultado("ENTREGADO", "Entregá: " + canje.getPrizeName() + ". No suma visita.",
                    v.nombre(), v.fotoUrl(), pelicula, horario, null, null);
        }

        boolean nueva = true;
        if (visitRepo.existsByUserIdAndScreeningId(userId, elegida.getId())) {
            nueva = false;
        } else {
            CinemaVisit visita = new CinemaVisit();
            visita.setUserId(userId);
            visita.setCinemaId(cine.getId());
            visita.setScreeningId(elegida.getId());
            visita.setScannedBy(staffId);
            try {
                visitRepo.saveAndFlush(visita);
            } catch (DataIntegrityViolationException e) {
                nueva = false; // dos escaneos casi simultáneos: ya quedó registrada
            }
        }
        long total = visitRepo.countByUserIdAndCinemaId(userId, cine.getId());
        if (nueva) visitaAvisos.avisar(userId, v.nombre(), cine.getName(), pelicula, horario, total);
        return new Resultado(nueva ? "REGISTRADA" : "YA_REGISTRADA",
                nueva ? "Visita registrada." : "Esta persona ya tiene su visita en esta función.",
                v.nombre(), v.fotoUrl(), pelicula, horario, total, null);
    }
}