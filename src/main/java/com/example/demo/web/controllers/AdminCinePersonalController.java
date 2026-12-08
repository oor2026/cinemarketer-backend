package com.example.demo.web.controllers;

import com.example.demo.domain.cinema.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.*;

/** Alta y gestión del personal de cada cine, solo para el admin de Cinemarketer. */
@RestController
@RequestMapping("/api/admin/cartelera-propia")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminCinePersonalController {

    private static final SecureRandom RND = new SecureRandom();

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AdminCinePersonalController.class);

    private final CineStaffRepository staffRepo;
    private final CinemaRepository cinemaRepo;
    private final PasswordEncoder encoder;
    private final com.example.demo.application.services.EmailService emailService;

    public AdminCinePersonalController(CineStaffRepository staffRepo, CinemaRepository cinemaRepo, PasswordEncoder encoder,
                                       com.example.demo.application.services.EmailService emailService) {
        this.staffRepo = staffRepo;
        this.cinemaRepo = cinemaRepo;
        this.encoder = encoder;
        this.emailService = emailService;
    }

    /** Manda los datos de ingreso por mail. Si falla, no se corta el alta: se avisa en la respuesta. */
    private boolean enviarAcceso(CineStaff s, String clave, boolean reinicio) {
        try {
            String cine = cinemaRepo.findById(s.getCinemaId()).map(Cinema::getName).orElse("tu cine");
            emailService.sendCinePersonalAccessEmail(s.getEmail(), s.getName(), cine, s.getType().name(), clave, reinicio);
            return true;
        } catch (Exception e) {
            log.error("No se pudo enviar el mail de acceso a {}: {}", s.getEmail(), e.getMessage());
            return false;
        }
    }

    private static ResponseEntity<Map<String, Object>> error(String msg) {
        return ResponseEntity.badRequest().body(Map.of("error", msg));
    }

    private static Map<String, Object> dto(CineStaff s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("name", s.getName());
        m.put("email", s.getEmail());
        m.put("type", s.getType().name());
        m.put("active", s.isActive());
        m.put("mustChangePassword", s.isMustChangePassword());
        m.put("lastLoginAt", s.getLastLoginAt() == null ? null : s.getLastLoginAt().toString());
        return m;
    }

    /** 10 caracteres sin ambiguos (0/O, 1/l/I), con mayúscula, minúscula y número: cumple la regla de contraseñas. */
    private static String claveTemporal() {
        String may = "ABCDEFGHJKMNPQRSTUVWXYZ", min = "abcdefghijkmnpqrstuvwxyz", num = "23456789";
        String todo = may + min + num;
        List<Character> c = new ArrayList<>();
        c.add(may.charAt(RND.nextInt(may.length())));
        c.add(num.charAt(RND.nextInt(num.length())));
        while (c.size() < 10) c.add(todo.charAt(RND.nextInt(todo.length())));
        Collections.shuffle(c, RND);
        StringBuilder sb = new StringBuilder();
        c.forEach(sb::append);
        return sb.toString();
    }

    private static CineStaffType tipo(Object v) {
        try { return CineStaffType.valueOf(String.valueOf(v)); } catch (Exception e) { return null; }
    }

    @GetMapping("/cines/{cinemaId}/personal")
    public List<Map<String, Object>> listar(@PathVariable Long cinemaId) {
        return staffRepo.findByCinemaIdOrderByNameAsc(cinemaId).stream().map(AdminCinePersonalController::dto).toList();
    }

    @PostMapping("/cines/{cinemaId}/personal")
    @Transactional
    public ResponseEntity<?> crear(@PathVariable Long cinemaId, @RequestBody Map<String, Object> b) {
        Cinema cine = cinemaRepo.findById(cinemaId).orElse(null);
        if (cine == null || !cine.isManual()) return error("Cine manual no encontrado");
        String name = b.get("name") == null ? "" : b.get("name").toString().trim();
        String email = b.get("email") == null ? "" : b.get("email").toString().trim().toLowerCase();
        CineStaffType type = tipo(b.get("type"));
        if (name.isEmpty()) return error("Falta el nombre");
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) return error("Email inválido");
        if (type == null) return error("Elegí el permiso: escaneador o administrador");
        if (staffRepo.existsByEmailIgnoreCase(email)) return error("Ya existe una cuenta de personal con ese email");

        String clave = claveTemporal();
        CineStaff s = new CineStaff();
        s.setCinemaId(cinemaId);
        s.setName(name);
        s.setEmail(email);
        s.setType(type);
        s.setPassword(encoder.encode(clave));
        s.setMustChangePassword(true);
        staffRepo.save(s);
        boolean enviado = enviarAcceso(s, clave, false);
        return ResponseEntity.ok(Map.of("personal", dto(s), "claveTemporal", clave, "emailEnviado", enviado));
    }

    /** Cambia el permiso y/o activa o desactiva la cuenta. Body: { "type": "SCANNER|ADMIN", "active": true|false }. */
    @PutMapping("/personal/{id}")
    @Transactional
    public ResponseEntity<?> editar(@PathVariable Long id, @RequestBody Map<String, Object> b) {
        CineStaff s = staffRepo.findById(id).orElse(null);
        if (s == null) return error("Cuenta no encontrada");
        if (b.containsKey("type")) {
            CineStaffType t = tipo(b.get("type"));
            if (t == null) return error("Permiso inválido");
            s.setType(t);
        }
        if (b.containsKey("active")) s.setActive(Boolean.parseBoolean(String.valueOf(b.get("active"))));
        return ResponseEntity.ok(dto(staffRepo.save(s)));
    }

    @PostMapping("/personal/{id}/reiniciar-clave")
    @Transactional
    public ResponseEntity<?> reiniciarClave(@PathVariable Long id) {
        CineStaff s = staffRepo.findById(id).orElse(null);
        if (s == null) return error("Cuenta no encontrada");
        String clave = claveTemporal();
        s.setPassword(encoder.encode(clave));
        s.setMustChangePassword(true);
        staffRepo.save(s);
        boolean enviado = s.isActive() && enviarAcceso(s, clave, true);
        return ResponseEntity.ok(Map.of("personal", dto(s), "claveTemporal", clave, "emailEnviado", enviado));
    }
}