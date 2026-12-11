package com.example.demo.web.controllers;

import com.example.demo.application.services.VisitaService;
import com.example.demo.application.services.VisitasMetricasService;
import com.example.demo.domain.cinema.*;
import com.example.demo.infrastructure.security.CustomUserDetailsService;
import com.example.demo.infrastructure.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Lo que hace el personal de un cine una vez que inició sesión (cuentas de cine_staff). */
@RestController
@RequestMapping("/api/cine")
public class CineStaffController {

    private static final String REGEX_CLAVE = "(?=.*[A-Z])(?=.*\\d)[A-Za-z\\d@!_-]{8,}$";

    private final CineStaffRepository staffRepo;
    private final CinemaRepository cinemaRepo;
    private final CinemaVisitRepository visitRepo;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final VisitaService visitaService;
    private final VisitasMetricasService metricasService;

    // Límite de intentos de login por IP: 8 fallos en 15 minutos.
    private final Map<String, long[]> intentos = new ConcurrentHashMap<>();

    public CineStaffController(CineStaffRepository staffRepo, CinemaRepository cinemaRepo,
                               CinemaVisitRepository visitRepo, PasswordEncoder encoder, JwtService jwtService,
                               CustomUserDetailsService userDetailsService, VisitaService visitaService,
                               VisitasMetricasService metricasService) {
        this.staffRepo = staffRepo;
        this.cinemaRepo = cinemaRepo;
        this.visitRepo = visitRepo;
        this.encoder = encoder;
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.visitaService = visitaService;
        this.metricasService = metricasService;
    }

    private static ResponseEntity<Map<String, Object>> error(int status, String msg) {
        return ResponseEntity.status(status).body(Map.of("message", msg));
    }

    private static String ip(HttpServletRequest r) {
        String f = r.getHeader("X-Forwarded-For");
        return (f != null && !f.isBlank()) ? f.split(",")[0].trim() : r.getRemoteAddr();
    }

    private boolean bloqueado(String ip) {
        long[] a = intentos.get(ip);
        if (a == null) return false;
        if (System.currentTimeMillis() - a[1] > 15 * 60_000L) { intentos.remove(ip); return false; }
        return a[0] >= 8;
    }

    private void falloLogin(String ip) {
        long ahora = System.currentTimeMillis();
        intentos.compute(ip, (k, a) -> a == null ? new long[]{1, ahora} : new long[]{a[0] + 1, a[1]});
    }

    private CineStaff actual() {
        String nombre = SecurityContextHolder.getContext().getAuthentication().getName();
        if (nombre == null || !nombre.startsWith(CustomUserDetailsService.PREFIJO_PERSONAL_CINE)) return null;
        return staffRepo.findByEmailIgnoreCase(nombre.substring(CustomUserDetailsService.PREFIJO_PERSONAL_CINE.length()))
                .filter(CineStaff::isActive).orElse(null);
    }

    private Map<String, Object> info(CineStaff s) {
        Cinema c = cinemaRepo.findById(s.getCinemaId()).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nombre", s.getName());
        m.put("email", s.getEmail());
        m.put("tipo", s.getType().name());
        m.put("cine", c == null ? "" : c.getName());
        m.put("logoUrl", c == null ? null : c.getLogoUrl());
        m.put("debeCambiarClave", s.isMustChangePassword());
        return m;
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body, HttpServletRequest req) {
        String ip = ip(req);
        if (bloqueado(ip)) return error(429, "Demasiados intentos fallidos. Reintentá en unos minutos.");
        String email = body.getOrDefault("email", "").trim().toLowerCase();
        String clave = body.getOrDefault("password", "");
        CineStaff s = staffRepo.findByEmailIgnoreCase(email).orElse(null);
        if (s == null || !s.isActive() || !encoder.matches(clave, s.getPassword())) {
            falloLogin(ip);
            return error(401, "El email o la contraseña son incorrectos.");
        }
        intentos.remove(ip);
        s.setLastLoginAt(LocalDateTime.now());
        staffRepo.save(s);
        UserDetails ud = userDetailsService.loadUserByUsername(CustomUserDetailsService.PREFIJO_PERSONAL_CINE + s.getEmail());
        Map<String, Object> r = info(s);
        r.put("token", jwtService.generateToken(ud));
        return ResponseEntity.ok(r);
    }

    @GetMapping("/me")
    public ResponseEntity<?> me() {
        CineStaff s = actual();
        if (s == null) return error(403, "Cuenta no habilitada.");
        return ResponseEntity.ok(info(s));
    }

    @PostMapping("/auth/cambiar-clave")
    public ResponseEntity<?> cambiarClave(@RequestBody Map<String, String> body) {
        CineStaff s = actual();
        if (s == null) return error(403, "Cuenta no habilitada.");
        String nueva = body.getOrDefault("nueva", "");
        if (!encoder.matches(body.getOrDefault("actual", ""), s.getPassword())) return error(400, "La contraseña actual no es correcta.");
        if (!nueva.matches(REGEX_CLAVE)) {
            return error(400, "La contraseña debe tener al menos 8 caracteres, una mayúscula y un número. Solo se permiten letras, números y los caracteres @ ! - _");
        }
        s.setPassword(encoder.encode(nueva));
        s.setMustChangePassword(false);
        staffRepo.save(s);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    /**
     * Body: { "t": token del QR, "f": id de la función elegida (opcional),
     * "c": id del canje a entregar (opcional), "a": "VISITA" para registrar visita aunque haya premios (opcional) }.
     * El cine sale de la cuenta, no del pedido.
     */
    @PostMapping("/escanear")
    public ResponseEntity<?> escanear(@RequestBody Map<String, String> body) {
        CineStaff s = actual();
        if (s == null) return error(403, "Cuenta no habilitada.");
        if (s.isMustChangePassword()) return error(403, "Primero cambiá tu contraseña.");
        Cinema cine = cinemaRepo.findById(s.getCinemaId()).filter(c -> Boolean.TRUE.equals(c.getActive())).orElse(null);
        if (cine == null) return error(403, "El cine de tu cuenta no está habilitado.");
        Long funcionId = null;
        try {
            String f = body.get("f");
            if (f != null && !f.isBlank()) funcionId = Long.valueOf(f.trim());
        } catch (NumberFormatException ignore) { }
        Long canjeId = null;
        try {
            String c = body.get("c");
            if (c != null && !c.isBlank()) canjeId = Long.valueOf(c.trim());
        } catch (NumberFormatException ignore) { }
        boolean soloVisita = "VISITA".equals(body.get("a"));
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .body(visitaService.registrarEn(cine, body.get("t"), funcionId, s.getId(), canjeId, soloVisita));
    }

    /** Resumen mínimo para el panel del administrador del cine (se amplía más adelante). */
    @GetMapping("/resumen")
    public ResponseEntity<?> resumen() {
        CineStaff s = actual();
        if (s == null || s.getType() != CineStaffType.ADMIN) return error(403, "No tenés permiso para ver el panel.");
        Long id = s.getCinemaId();
        Map<String, Object> r = new LinkedHashMap<>(info(s));
        r.put("visitasTotales", visitRepo.countByCinemaId(id));
        // Inicio del día en Buenos Aires, expresado en la hora del servidor (con la que se guarda visited_at).
        LocalDateTime inicioHoy = LocalDate.now(java.time.ZoneId.of("America/Argentina/Buenos_Aires"))
                .atStartOfDay(java.time.ZoneId.of("America/Argentina/Buenos_Aires"))
                .withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
        r.put("visitasHoy", visitRepo.countByCinemaIdAndVisitedAtAfter(id, inicioHoy));
        r.put("visitasUltimos7Dias", visitRepo.countByCinemaIdAndVisitedAtAfter(id, LocalDateTime.now().minusDays(7)));
        return ResponseEntity.ok(r);
    }

    /** Métricas del programa para el administrador del cine: solo cantidades, sin datos de personas. */
    @GetMapping("/metricas")
    public ResponseEntity<?> metricas() {
        CineStaff s = actual();
        if (s == null || s.getType() != CineStaffType.ADMIN) return error(403, "No tenés permiso para ver las métricas.");
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .body(metricasService.calcular(s.getCinemaId()));
    }
}