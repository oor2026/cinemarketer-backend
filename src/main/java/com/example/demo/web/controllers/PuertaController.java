package com.example.demo.web.controllers;

import com.example.demo.application.services.VisitaService;
import com.example.demo.domain.cinema.Cinema;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/** La "puerta" de un cine: sin login, se autoriza con la clave del cine (ver Cinema.doorKey). */
@RestController
@RequestMapping("/api/public/puerta")
public class PuertaController {

    private final VisitaService visitaService;

    public PuertaController(VisitaService visitaService) {
        this.visitaService = visitaService;
    }

    /** Nombre y logo del cine de una clave, para mostrarlos en la pantalla de puerta. */
    @GetMapping("/info")
    public ResponseEntity<?> info(@RequestParam("k") String clave) {
        Cinema c = visitaService.cineDeLaPuerta(clave);
        if (c == null) return ResponseEntity.status(404).body(Map.of("error", "Enlace de puerta no válido"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("cine", c.getName());
        m.put("logoUrl", c.getLogoUrl());
        return ResponseEntity.ok().header("Cache-Control", "no-store").body(m);
    }

    /**
     * Body: { "k": clave del cine, "t": token del QR de la credencial, "f": id de la función elegida (opcional) }.
     * Siempre 200: el resultado va en "estado".
     */
    @PostMapping("/escanear")
    public ResponseEntity<?> escanear(@RequestBody Map<String, String> body) {
        Long funcionId = null;
        try {
            String f = body.get("f");
            if (f != null && !f.isBlank()) funcionId = Long.valueOf(f.trim());
        } catch (NumberFormatException ignore) { }
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .body(visitaService.registrar(body.get("k"), body.get("t"), funcionId));
    }
}