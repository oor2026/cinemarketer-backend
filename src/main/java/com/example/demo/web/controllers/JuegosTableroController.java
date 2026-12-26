package com.example.demo.web.controllers;

import com.example.demo.application.services.JuegoAdminService.JuegoException;
import com.example.demo.application.services.JuegoPublicoService.ResponderRequest;
import com.example.demo.application.services.JuegoTableroService;
import com.example.demo.application.services.JuegoTableroService.ElegirPersonajeRequest;
import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Juego de tablero (público). Mismas reglas de acceso que la trivia, no hace falta tocar SecurityConfig.
 *
 *   GET  /api/public/juegos/{slug}/tablero              el tablero, sus casilleros especiales y "yo"
 *                                                        (con token de sesión o ?t=... si es sin registro)
 * Con cuenta de Cinemarketer (con login):
 *   POST /api/juegos/{slug}/tablero/tirar               tira el dado
 *   POST /api/juegos/{slug}/tablero/responder           { "preguntaId": 12, "opcion": 3 }
 *   POST /api/juegos/{slug}/tablero/personaje           { "personajeId": 4 }  (una sola vez, antes del primer tiro)
 * Sin registro (el jugador se identifica con ?t=...):
 *   POST /api/public/juegos/{slug}/tablero/tirar?t=...
 *   POST /api/public/juegos/{slug}/tablero/responder?t=...
 *   POST /api/public/juegos/{slug}/tablero/personaje?t=...
 *
 * La landing (GET /api/public/juegos/{slug}), anotarse y reclamar el premio son los mismos de la trivia.
 */
@RestController
public class JuegosTableroController {

    private final JuegoTableroService service;
    private final UserRepository userRepository;

    public JuegosTableroController(JuegoTableroService service, UserRepository userRepository) {
        this.service = service;
        this.userRepository = userRepository;
    }

    @GetMapping("/api/public/juegos/{slug}/tablero")
    public ResponseEntity<?> tablero(@PathVariable String slug, @AuthenticationPrincipal UserDetails userDetails,
                                     @RequestParam(value = JuegosPublicoController.PARAM_TOKEN, required = false) String token) {
        return ResponseEntity.ok(service.tablero(slug, usuarioOpcional(userDetails), token));
    }

    // ---------- Con cuenta de Cinemarketer ----------
    @PostMapping("/api/juegos/{slug}/tablero/tirar")
    public ResponseEntity<?> tirar(@PathVariable String slug, @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.tirar(slug, usuario(userDetails), null));
    }

    @PostMapping("/api/juegos/{slug}/tablero/responder")
    public ResponseEntity<?> responder(@PathVariable String slug, @RequestBody ResponderRequest req,
                                       @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.responder(slug, usuario(userDetails), null, req));
    }

    @PostMapping("/api/juegos/{slug}/tablero/personaje")
    public ResponseEntity<?> personaje(@PathVariable String slug, @RequestBody ElegirPersonajeRequest req,
                                       @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(service.elegirPersonaje(slug, usuario(userDetails), null, req));
    }

    // ---------- Sin registro ----------
    @PostMapping("/api/public/juegos/{slug}/tablero/tirar")
    public ResponseEntity<?> tirarSinRegistro(@PathVariable String slug,
                                              @RequestParam(value = JuegosPublicoController.PARAM_TOKEN, required = false) String token) {
        return ResponseEntity.ok(service.tirar(slug, null, token));
    }

    @PostMapping("/api/public/juegos/{slug}/tablero/responder")
    public ResponseEntity<?> responderSinRegistro(@PathVariable String slug, @RequestBody ResponderRequest req,
                                                  @RequestParam(value = JuegosPublicoController.PARAM_TOKEN, required = false) String token) {
        return ResponseEntity.ok(service.responder(slug, null, token, req));
    }

    @PostMapping("/api/public/juegos/{slug}/tablero/personaje")
    public ResponseEntity<?> personajeSinRegistro(@PathVariable String slug, @RequestBody ElegirPersonajeRequest req,
                                                  @RequestParam(value = JuegosPublicoController.PARAM_TOKEN, required = false) String token) {
        return ResponseEntity.ok(service.elegirPersonaje(slug, null, token, req));
    }

    private User usuario(UserDetails userDetails) {
        User u = usuarioOpcional(userDetails);
        if (u == null) throw new JuegoException(401, "Ingresá a tu cuenta para jugar");
        return u;
    }

    private User usuarioOpcional(UserDetails userDetails) {
        if (userDetails == null) return null;
        return userRepository.findByEmail(userDetails.getUsername()).orElse(null);
    }

    @ExceptionHandler(JuegoException.class)
    public ResponseEntity<?> error(JuegoException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }
}
