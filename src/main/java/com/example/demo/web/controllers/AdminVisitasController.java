package com.example.demo.web.controllers;

import com.example.demo.application.services.PremiosVisitasService;
import com.example.demo.application.services.CanjeAvisos;
import com.example.demo.domain.user.UserRepository;
import com.example.demo.domain.cinema.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Admin del programa de visitas: premios de cada cine y registro de canjes. */
@RestController
@RequestMapping("/api/admin/visitas")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminVisitasController {

    private final CinemaRepository cinemaRepo;
    private final CinemaPrizeRepository prizeRepo;
    private final CinemaRedemptionRepository redemptionRepo;
    private final PremiosVisitasService premiosService;
    private final CanjeAvisos canjeAvisos;
    private final UserRepository userRepository;

    public AdminVisitasController(CinemaRepository cinemaRepo, CinemaPrizeRepository prizeRepo,
                                  CinemaRedemptionRepository redemptionRepo, PremiosVisitasService premiosService,
                                  CanjeAvisos canjeAvisos, UserRepository userRepository) {
        this.cinemaRepo = cinemaRepo;
        this.prizeRepo = prizeRepo;
        this.redemptionRepo = redemptionRepo;
        this.premiosService = premiosService;
        this.canjeAvisos = canjeAvisos;
        this.userRepository = userRepository;
    }

    private static ResponseEntity<Map<String, Object>> error(String msg) {
        return ResponseEntity.badRequest().body(Map.of("error", msg));
    }

    private static String texto(Map<String, Object> b, String k) {
        Object v = b.get(k);
        return v == null ? null : v.toString().trim();
    }

    private static Integer entero(Map<String, Object> b, String k) {
        Object v = b.get(k);
        if (v == null || v.toString().isBlank()) return null;
        try { return Integer.valueOf(v.toString().trim()); } catch (Exception e) { return null; }
    }

    private Map<String, Object> premioDto(CinemaPrize p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("cinemaId", p.getCinemaId());
        m.put("name", p.getName());
        m.put("description", p.getDescription());
        m.put("visitsRequired", p.getVisitsRequired());
        m.put("active", p.isActive());
        return m;
    }

    private Map<String, Object> canjeDto(CinemaRedemption r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("userId", r.getUserId());
        m.put("prizeName", r.getPrizeName());
        m.put("visitsUsed", r.getVisitsUsed());
        m.put("status", r.getStatus().name());
        m.put("createdAt", r.getCreatedAt() == null ? null : r.getCreatedAt().toString());
        m.put("deliveredAt", r.getDeliveredAt() == null ? null : r.getDeliveredAt().toString());
        m.put("deliveredBy", r.getDeliveredBy());
        m.put("deliveryScreeningId", r.getDeliveryScreeningId());
        m.put("cancelledAt", r.getCancelledAt() == null ? null : r.getCancelledAt().toString());
        m.put("cancelReason", r.getCancelReason());
        return m;
    }

    /** Valida y copia los datos del formulario. Devuelve el mensaje de error, o null si está todo bien. */
    private String aplicarPremio(CinemaPrize p, Map<String, Object> b) {
        String name = texto(b, "name");
        if (name == null || name.isEmpty()) return "Falta el nombre del premio";
        if (name.length() > 120) return "El nombre es demasiado largo";
        String desc = texto(b, "description");
        if (desc != null && desc.length() > 300) return "La descripción es demasiado larga";
        Integer visitas = entero(b, "visitsRequired");
        if (visitas == null || visitas < 1 || visitas > 50) return "Las visitas necesarias deben estar entre 1 y 50";
        p.setName(name);
        p.setDescription(desc == null || desc.isEmpty() ? null : desc);
        p.setVisitsRequired(visitas);
        if (b.containsKey("active")) p.setActive(Boolean.parseBoolean(b.get("active").toString()));
        return null;
    }

    @GetMapping("/cines/{cinemaId}/premios")
    public ResponseEntity<?> premios(@PathVariable Long cinemaId) {
        if (!cinemaRepo.existsById(cinemaId)) return error("Cine no encontrado");
        List<Map<String, Object>> r = prizeRepo.findByCinemaIdOrderByVisitsRequiredAsc(cinemaId)
                .stream().map(this::premioDto).toList();
        return ResponseEntity.ok(r);
    }

    @PostMapping("/cines/{cinemaId}/premios")
    @Transactional
    public ResponseEntity<?> crearPremio(@PathVariable Long cinemaId, @RequestBody Map<String, Object> b) {
        if (!cinemaRepo.existsById(cinemaId)) return error("Cine no encontrado");
        CinemaPrize p = new CinemaPrize();
        p.setCinemaId(cinemaId);
        p.setActive(false);
        String err = aplicarPremio(p, b);
        if (err != null) return error(err);
        return ResponseEntity.ok(premioDto(prizeRepo.save(p)));
    }

    @PutMapping("/premios/{id}")
    @Transactional
    public ResponseEntity<?> editarPremio(@PathVariable Long id, @RequestBody Map<String, Object> b) {
        CinemaPrize p = prizeRepo.findById(id).orElse(null);
        if (p == null) return error("Premio no encontrado");
        String err = aplicarPremio(p, b);
        if (err != null) return error(err);
        return ResponseEntity.ok(premioDto(prizeRepo.save(p)));
    }

    /** Últimos 200 canjes del cine, con el nombre de la persona. */
    @GetMapping("/cines/{cinemaId}/canjes")
    public ResponseEntity<?> canjes(@PathVariable Long cinemaId) {
        if (!cinemaRepo.existsById(cinemaId)) return error("Cine no encontrado");
        List<CinemaRedemption> canjes = redemptionRepo.findTop200ByCinemaIdOrderByCreatedAtDesc(cinemaId);
        Map<Long, String> nombres = new java.util.HashMap<>();
        userRepository.findAllById(canjes.stream().map(CinemaRedemption::getUserId).collect(java.util.stream.Collectors.toSet()))
                .forEach(u -> nombres.put(u.getId(), u.getName()));
        return ResponseEntity.ok(canjes.stream().map(c -> {
            Map<String, Object> m = canjeDto(c);
            m.put("userName", nombres.get(c.getUserId()));
            return m;
        }).toList());
    }

    /** Body: { "motivo": "..." } (obligatorio: queda como trazabilidad; la persona no lo ve). */
    @PostMapping("/canjes/{id}/anular")
    public ResponseEntity<?> anular(@PathVariable Long id, @RequestBody Map<String, Object> b) {
        String motivo = texto(b, "motivo");
        if (motivo == null || motivo.isEmpty()) return error("Indicá el motivo de la anulación");
        if (motivo.length() > 200) return error("El motivo es demasiado largo (máximo 200 caracteres)");
        try {
            CinemaRedemption r = premiosService.anular(id, motivo);
            canjeAvisos.anulado(r.getUserId(), r.getCinemaId(), r.getPrizeName(), r.getVisitsUsed());
            return ResponseEntity.ok(canjeDto(r));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return error(e.getMessage());
        }
    }


    /** Marca un canje pendiente como entregado a mano (respaldo si no se validó en la puerta). */
    @PostMapping("/canjes/{id}/entregar")
    public ResponseEntity<?> entregar(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(canjeDto(premiosService.entregarManual(id)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return error(e.getMessage());
        }
    }
}