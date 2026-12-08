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

    public record Resultado(String estado, String mensaje, String nombre, String fotoUrl,
                            String pelicula, String horario, Long visitasEnElCine, List<Opcion> opciones) {}

    private final CinemaRepository cinemaRepo;
    private final ManualScreeningRepository screeningRepo;
    private final CinemaVisitRepository visitRepo;
    private final CredencialService credencialService;
    private final VisitaAvisos visitaAvisos;
    private final long antesSeg;
    private final long despuesSeg;
    private final Clock reloj = Clock.system(ZoneId.of("America/Argentina/Buenos_Aires"));

    public VisitaService(CinemaRepository cinemaRepo, ManualScreeningRepository screeningRepo,
                         CinemaVisitRepository visitRepo, CredencialService credencialService,
                         VisitaAvisos visitaAvisos,
                         @Value("${visitas.ventana-antes-min:30}") int antesMin,
                         @Value("${visitas.ventana-despues-min:30}") int despuesMin) {
        this.cinemaRepo = cinemaRepo;
        this.screeningRepo = screeningRepo;
        this.visitRepo = visitRepo;
        this.credencialService = credencialService;
        this.visitaAvisos = visitaAvisos;
        this.antesSeg = Math.max(0, antesMin) * 60L;
        this.despuesSeg = Math.max(0, despuesMin) * 60L;
    }

    private static Resultado sin(String estado, String mensaje) {
        return new Resultado(estado, mensaje, null, null, null, null, null, null);
    }

    /** Cine de una clave de puerta, solo si está activo (para mostrar su nombre en la pantalla de puerta). */
    public Cinema cineDeLaPuerta(String doorKey) {
        if (doorKey == null || doorKey.isBlank()) return null;
        return cinemaRepo.findByDoorKey(doorKey.trim())
                .filter(c -> Boolean.TRUE.equals(c.getActive())).orElse(null);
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

    /**
     * screeningId es opcional: la primera vez va en null. Si hay una sola función en ventana se registra directo;
     * si hay varias, devuelve ELEGIR_FUNCION con las opciones y el boletero vuelve a llamar con la elegida.
     * La función elegida siempre se valida contra las del cine de la clave.
     */
    public Resultado registrar(String doorKey, String token, Long screeningId) {
        Cinema cine = cineDeLaPuerta(doorKey);
        if (cine == null) return sin("PUERTA_INVALIDA", "Este enlace de puerta no es válido. Pedí uno nuevo a Cinemarketer.");
        return registrarEn(cine, token, screeningId, null);
    }

    /** Registro para un cine ya identificado: por la clave de puerta (staffId null) o por la cuenta del personal. */
    public Resultado registrarEn(Cinema cine, String token, Long screeningId, Long staffId) {
        CredencialVerificacionDto v = credencialService.verificar(token);
        if (!"VALIDA".equals(v.estado())) return sin(v.estado(), v.mensaje());
        Long userId = credencialService.idDelToken(token).orElse(null);
        if (userId == null) return sin("INVALIDA", "Este código no corresponde a una credencial de Cinemarketer.");

        List<ManualScreening> enVentana = funcionesEnVentana(cine, LocalDateTime.now(reloj));
        if (enVentana.isEmpty()) {
            return new Resultado("SIN_FUNCION", "No hay una función de este cine en este horario.",
                    v.nombre(), v.fotoUrl(), null, null, null, null);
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