package com.example.demo.web.controllers;

import com.example.demo.application.services.JuegoAdminService.JuegoException;
import com.example.demo.application.services.JuegoTableroAdminService;
import com.example.demo.application.services.JuegoTableroAdminService.CasilleroRequest;
import com.example.demo.application.services.JuegoTableroAdminService.ConfigRequest;
import com.example.demo.application.services.JuegoTableroAdminService.GenerarRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Juego de tablero (admin). Protegido por "/api/admin/**" (solo ADMIN).
 *   GET    /api/admin/juegos/campanias/{id}/tablero                    configuración + casilleros especiales
 *   PUT    /api/admin/juegos/campanias/{id}/tablero                    { casilleros, tirosPorDia, bonusMeta, sonido...Url }
 *   POST   /api/admin/juegos/campanias/{id}/tablero/generar            { "pedidos": [ { "tipo": "SUMA", "cantidad": 5, "valor": 10 }, ... ] }
 *   PUT    /api/admin/juegos/campanias/{id}/tablero/casilleros         [ { "posicion": 7, "tipo": "PREGUNTA", "valor": 20 }, ... ]
 *   POST   /api/admin/juegos/campanias/{id}/tablero/imagen             multipart, campo "image"
 *   DELETE /api/admin/juegos/campanias/{id}/tablero/imagen
 *   POST   /api/admin/juegos/campanias/{id}/tablero/imagenes/{cual}    multipart, campo "image"; cual = tablero | fondo | salida | meta
 *   DELETE /api/admin/juegos/campanias/{id}/tablero/imagenes/{cual}
 *   POST   /api/admin/juegos/campanias/{id}/tablero/personajes         multipart: "nombre" + "image"
 *   DELETE /api/admin/juegos/campanias/{id}/tablero/personajes/{personajeId}
 *   POST   /api/admin/juegos/campanias/{id}/tablero/sonidos/{cual}     multipart, campo "audio"; cual = acierto | error | fondo
 *   DELETE /api/admin/juegos/campanias/{id}/tablero/sonidos/{cual}
 *   GET    /api/admin/juegos/campanias/{id}/tablero/historial/{participanteId}   todos los tiros de un jugador
 */
@RestController
@RequestMapping("/api/admin/juegos/campanias/{id}/tablero")
public class AdminJuegosTableroController {

    private final JuegoTableroAdminService service;

    public AdminJuegosTableroController(JuegoTableroAdminService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> ver(@PathVariable Long id) {
        return ResponseEntity.ok(service.ver(id));
    }

    @PutMapping
    public ResponseEntity<?> guardarConfig(@PathVariable Long id, @RequestBody ConfigRequest req) {
        return ResponseEntity.ok(service.guardarConfig(id, req));
    }

    @PostMapping("/generar")
    public ResponseEntity<?> generar(@PathVariable Long id, @RequestBody GenerarRequest req) {
        return ResponseEntity.ok(service.generar(id, req));
    }

    @PutMapping("/casilleros")
    public ResponseEntity<?> guardarCasilleros(@PathVariable Long id, @RequestBody List<CasilleroRequest> casilleros) {
        return ResponseEntity.ok(service.guardarCasilleros(id, casilleros));
    }

    @PostMapping("/imagen")
    public ResponseEntity<?> subirImagen(@PathVariable Long id, @RequestParam("image") MultipartFile archivo) {
        return ResponseEntity.ok(service.subirImagen(id, archivo));
    }

    @DeleteMapping("/imagen")
    public ResponseEntity<?> quitarImagen(@PathVariable Long id) {
        return ResponseEntity.ok(service.quitarImagen(id));
    }

    @PostMapping("/imagenes/{cual}")
    public ResponseEntity<?> subirImagenDe(@PathVariable Long id, @PathVariable String cual,
                                           @RequestParam("image") MultipartFile archivo) {
        return ResponseEntity.ok(service.subirImagen(id, cual, archivo));
    }

    @DeleteMapping("/imagenes/{cual}")
    public ResponseEntity<?> quitarImagenDe(@PathVariable Long id, @PathVariable String cual) {
        return ResponseEntity.ok(service.quitarImagen(id, cual));
    }

    @PostMapping("/personajes")
    public ResponseEntity<?> agregarPersonaje(@PathVariable Long id, @RequestParam("nombre") String nombre,
                                              @RequestParam("image") MultipartFile archivo) {
        return ResponseEntity.ok(service.agregarPersonaje(id, nombre, archivo));
    }

    @DeleteMapping("/personajes/{personajeId}")
    public ResponseEntity<?> quitarPersonaje(@PathVariable Long id, @PathVariable Long personajeId) {
        return ResponseEntity.ok(service.quitarPersonaje(id, personajeId));
    }

    @PostMapping("/sonidos/{cual}")
    public ResponseEntity<?> subirSonido(@PathVariable Long id, @PathVariable String cual,
                                         @RequestParam("audio") MultipartFile archivo) {
        return ResponseEntity.ok(service.subirSonido(id, cual, archivo));
    }

    @DeleteMapping("/sonidos/{cual}")
    public ResponseEntity<?> quitarSonido(@PathVariable Long id, @PathVariable String cual) {
        return ResponseEntity.ok(service.quitarSonido(id, cual));
    }

    @GetMapping("/historial/{participanteId}")
    public ResponseEntity<?> historial(@PathVariable Long id, @PathVariable Long participanteId) {
        return ResponseEntity.ok(service.historial(id, participanteId));
    }

    @ExceptionHandler(JuegoException.class)
    public ResponseEntity<?> error(JuegoException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }
}
