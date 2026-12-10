package com.example.demo.application.services;

import com.example.demo.domain.cinema.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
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

    private final CinemaPrizeRepository prizeRepo;
    private final CinemaRedemptionRepository redemptionRepo;
    private final CinemaVisitRepository visitRepo;
    private final CinemaRepository cinemaRepo;

    public PremiosVisitasService(CinemaPrizeRepository prizeRepo, CinemaRedemptionRepository redemptionRepo,
                                 CinemaVisitRepository visitRepo, CinemaRepository cinemaRepo) {
        this.prizeRepo = prizeRepo;
        this.redemptionRepo = redemptionRepo;
        this.visitRepo = visitRepo;
        this.cinemaRepo = cinemaRepo;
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
        r.setReferenceValue(p.getReferenceValue());
        r.setCoveredPercent(p.getCoveredPercent());
        try {
            return redemptionRepo.saveAndFlush(r);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException("Ya tenés este canje pendiente. Presentate en el cine para retirarlo.");
        }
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
}