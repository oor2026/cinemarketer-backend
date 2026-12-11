package com.example.demo.application.services;

import com.example.demo.domain.cinema.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Canje de visitas por premios. Los errores de regla de negocio salen como IllegalArgumentException
 * o IllegalStateException con un mensaje listo para mostrar.
 */
@Service
public class PremiosVisitasService {

    /** Estado de un premio para una persona: cuántas visitas le faltan y si puede canjear. */
    public record Progreso(Long premioId, String nombre, String descripcion, int visitasRequeridas,
                           long visitasDisponibles, boolean puedeCanjear, boolean pendiente) {}

    /** Un canje de la persona, para mostrarle su historial. */
    public record CanjeResumen(Long id, String premio, String estado, String creado, String entregado) {}

    /** Todo lo que ve la persona de un cine: sus visitas, su avance en cada premio y sus canjes. */
    public record CineProgreso(Long cinemaId, String cine, String logoUrl, long visitas, long visitasDisponibles,
                               List<Progreso> premios, List<CanjeResumen> canjes) {}

    public record CanjeHistorial(Long id, String premio, String cine, String estado, long visitasUsadas, String creado) {}

    private final CinemaPrizeRepository prizeRepo;
    private final CinemaRedemptionRepository redemptionRepo;
    private final CinemaVisitRepository visitRepo;
    private final CinemaRepository cinemaRepo;
    private final CanjeAvisos canjeAvisos;

    public PremiosVisitasService(CinemaPrizeRepository prizeRepo, CinemaRedemptionRepository redemptionRepo,
                                 CinemaVisitRepository visitRepo, CinemaRepository cinemaRepo,
                                 CanjeAvisos canjeAvisos) {
        this.prizeRepo = prizeRepo;
        this.redemptionRepo = redemptionRepo;
        this.visitRepo = visitRepo;
        this.cinemaRepo = cinemaRepo;
        this.canjeAvisos = canjeAvisos;
    }

    /** Visitas de la persona en el cine que todavía no gastó en canjes. */
    public long visitasDisponibles(Long userId, Long cinemaId) {
        long total = visitRepo.countByUserIdAndCinemaId(userId, cinemaId);
        long usadas = redemptionRepo.visitasConsumidas(userId, cinemaId, CanjeEstado.ANULADO);
        return Math.max(0, total - usadas);
    }

    /** Los premios activos del cine con el avance de esta persona. */
    @Transactional(readOnly = true)
    public List<Progreso> progreso(Long userId, Long cinemaId) {
        long disponibles = visitasDisponibles(userId, cinemaId);
        return prizeRepo.findByCinemaIdAndActiveTrueOrderByVisitsRequiredAsc(cinemaId).stream().map(p -> {
            boolean pendiente = redemptionRepo.existsByUserIdAndPrizeIdAndStatus(userId, p.getId(), CanjeEstado.PENDIENTE);
            return new Progreso(p.getId(), p.getName(), p.getDescription(), p.getVisitsRequired(), disponibles,
                    !pendiente && disponibles >= p.getVisitsRequired(), pendiente);
        }).toList();
    }

    @Transactional
    public CinemaRedemption canjear(Long userId, Long premioId) {
        CinemaPrize p = prizeRepo.bloquear(premioId)
                .orElseThrow(() -> new IllegalArgumentException("El premio no existe."));
        if (!p.isActive()) throw new IllegalStateException("Este premio no está disponible por ahora.");
        cinemaRepo.findById(p.getCinemaId()).filter(c -> Boolean.TRUE.equals(c.getActive()))
                .orElseThrow(() -> new IllegalStateException("Este cine no está habilitado por ahora."));
        if (redemptionRepo.existsByUserIdAndPrizeIdAndStatus(userId, p.getId(), CanjeEstado.PENDIENTE)) {
            throw new IllegalStateException("Ya tenés este canje pendiente. Presentate en el cine para retirarlo.");
        }
        long disponibles = visitasDisponibles(userId, p.getCinemaId());
        if (disponibles < p.getVisitsRequired()) {
            throw new IllegalStateException("Todavía no alcanzás las " + p.getVisitsRequired() + " visitas necesarias.");
        }
        CinemaRedemption r = new CinemaRedemption();
        r.setUserId(userId);
        r.setCinemaId(p.getCinemaId());
        r.setPrizeId(p.getId());
        r.setPrizeName(p.getName());
        r.setVisitsUsed(p.getVisitsRequired());
        try {
            return redemptionRepo.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException("Ya tenés este canje pendiente. Presentate en el cine para retirarlo.");
        }
    }

    /** Los cines donde la persona tiene visitas, con su avance hacia los premios. El de más visitas primero. */
    @Transactional(readOnly = true)
    public List<CineProgreso> misCines(Long userId) {
        List<CineProgreso> r = new ArrayList<>();
        for (Cinema c : cinemaRepo.findAllById(visitRepo.cinesDeLaPersona(userId))) {
            if (!Boolean.TRUE.equals(c.getActive())) continue;
            List<CanjeResumen> canjes = redemptionRepo
                    .findByUserIdAndCinemaIdOrderByCreatedAtDesc(userId, c.getId()).stream().limit(5)
                    .map(x -> new CanjeResumen(x.getId(), x.getPrizeName(), x.getStatus().name(),
                            x.getCreatedAt() == null ? null : x.getCreatedAt().toString(),
                            x.getDeliveredAt() == null ? null : x.getDeliveredAt().toString()))
                    .toList();
            r.add(new CineProgreso(c.getId(), c.getName(), c.getLogoUrl(),
                    visitRepo.countByUserIdAndCinemaId(userId, c.getId()),
                    visitasDisponibles(userId, c.getId()), progreso(userId, c.getId()), canjes));
        }
        r.sort((a, b) -> Long.compare(b.visitas(), a.visitas()));
        return r;
    }

    /** Todos los canjes por visitas de la persona (de todos los cines), del más nuevo al más viejo. */
    public List<CanjeHistorial> misCanjes(Long userId) {
        List<CinemaRedemption> canjes = redemptionRepo.findByUserIdOrderByCreatedAtDesc(userId);
        java.util.Map<Long, String> cines = new java.util.HashMap<>();
        cinemaRepo.findAllById(canjes.stream().map(CinemaRedemption::getCinemaId).collect(java.util.stream.Collectors.toSet()))
                .forEach(c -> cines.put(c.getId(), c.getName()));
        List<CanjeHistorial> out = new ArrayList<>();
        for (CinemaRedemption r : canjes) {
            out.add(new CanjeHistorial(r.getId(), r.getPrizeName(), cines.getOrDefault(r.getCinemaId(), "Cine"),
                    r.getStatus().name(), r.getVisitsUsed(), r.getCreatedAt() == null ? null : r.getCreatedAt().toString()));
        }
        return out;
    }

    /** Anula un canje pendiente. Las visitas vuelven a la persona. El motivo queda registrado. */
    @Transactional
    public CinemaRedemption anular(Long canjeId, String motivo) {
        CinemaRedemption r = redemptionRepo.findById(canjeId)
                .orElseThrow(() -> new IllegalArgumentException("Canje no encontrado."));
        if (r.getStatus() != CanjeEstado.PENDIENTE) {
            throw new IllegalStateException("Solo se puede anular un canje pendiente.");
        }
        r.setStatus(CanjeEstado.ANULADO);
        r.setCancelledAt(LocalDateTime.now());
        r.setCancelReason(motivo);
        return redemptionRepo.save(r);
    }


    /** Canjes pendientes de entrega que la persona tiene en un cine. */
    @Transactional(readOnly = true)
    public List<CinemaRedemption> pendientes(Long userId, Long cinemaId) {
        return redemptionRepo.findByUserIdAndCinemaIdOrderByCreatedAtDesc(userId, cinemaId).stream()
                .filter(x -> x.getStatus() == CanjeEstado.PENDIENTE).toList();
    }

    /**
     * Entrega un canje pendiente. La marca es una sola operación en la base: si dos celulares lo intentan a la vez,
     * solo uno lo logra. Avisa a la persona una vez confirmada la entrega.
     * staffId y screeningId van en null cuando la entrega se marca a mano desde el admin.
     */
    @Transactional
    public CinemaRedemption entregar(Long userId, Long canjeId, Long cinemaId, Long staffId, Long screeningId) {
        int n = redemptionRepo.marcarEntregado(canjeId, userId, cinemaId, CanjeEstado.PENDIENTE,
                CanjeEstado.ENTREGADO, LocalDateTime.now(), staffId, screeningId);
        if (n == 0) throw new IllegalStateException("Este canje ya no está pendiente.");
        CinemaRedemption r = redemptionRepo.findById(canjeId).orElseThrow();
        canjeAvisos.entregado(r.getUserId(), r.getCinemaId(), r.getPrizeName());
        return r;
    }

    /** Entrega marcada a mano desde el admin de Cinemarketer (respaldo cuando no se validó en la puerta). */
    @Transactional
    public CinemaRedemption entregarManual(Long canjeId) {
        CinemaRedemption r = redemptionRepo.findById(canjeId)
                .orElseThrow(() -> new IllegalArgumentException("Canje no encontrado."));
        return entregar(r.getUserId(), canjeId, r.getCinemaId(), null, null);
    }
}