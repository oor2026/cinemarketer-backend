package com.example.demo.web.controllers;

import com.example.demo.application.services.CanjeAvisos;
import com.example.demo.application.services.PremiosVisitasService;
import com.example.demo.domain.cinema.CinemaRedemption;
import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Premios por visitas, del lado de la persona: ver su avance en cada cine y canjear. */
@RestController
@RequestMapping("/api/premios-visitas")
public class PremiosUsuarioController {

    private final PremiosVisitasService premiosService;
    private final UserRepository userRepository;
    private final CanjeAvisos canjeAvisos;

    public PremiosUsuarioController(PremiosVisitasService premiosService, UserRepository userRepository, CanjeAvisos canjeAvisos) {
        this.premiosService = premiosService;
        this.userRepository = userRepository;
        this.canjeAvisos = canjeAvisos;
    }

    private static ResponseEntity<Map<String, Object>> error(int status, String msg) {
        return ResponseEntity.status(status).body(Map.of("message", msg));
    }

    /** Null si quien llama no es una persona usuaria (por ejemplo, una cuenta del personal de un cine). */
    private User usuarioActual() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserDetails ud)) return null;
        return userRepository.findByEmail(ud.getUsername()).orElse(null);
    }

    @GetMapping("/mis-cines")
    public ResponseEntity<?> misCines() {
        User u = usuarioActual();
        if (u == null) return error(403, "Cuenta no habilitada.");
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .body(premiosService.misCines(u.getId()));
    }

    @PostMapping("/premios/{id}/canjear")
    public ResponseEntity<?> canjear(@PathVariable Long id) {
        User u = usuarioActual();
        if (u == null || u.isSuspended() || !u.isActive()) return error(403, "Cuenta no habilitada.");
        try {
            CinemaRedemption r = premiosService.canjear(u.getId(), id);
            canjeAvisos.avisar(u.getId(), r.getCinemaId(), r.getPrizeName(), r.getVisitsUsed());
            return ResponseEntity.ok(Map.of("id", r.getId(), "premio", r.getPrizeName(), "estado", r.getStatus().name()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return error(400, e.getMessage());
        }
    }

    @GetMapping("/mis-canjes")
    public ResponseEntity<?> misCanjes() {
        User u = usuarioActual();
        if (u == null) return error(403, "Cuenta no habilitada.");
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .body(premiosService.misCanjes(u.getId()));
    }
}