package com.example.demo.web.controllers;

import com.example.demo.domain.cinema.*;
import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

/** Las visitas a cines de quien está logueado (Mi Sala). Solo las propias: no hay versión pública. */
@RestController
@RequestMapping("/api/visitas")
public class VisitaUsuarioController {

    private final UserRepository userRepository;
    private final CinemaVisitRepository visitRepo;
    private final CinemaRepository cinemaRepo;
    private final ManualScreeningRepository screeningRepo;

    public VisitaUsuarioController(UserRepository userRepository, CinemaVisitRepository visitRepo,
                                   CinemaRepository cinemaRepo, ManualScreeningRepository screeningRepo) {
        this.userRepository = userRepository;
        this.visitRepo = visitRepo;
        this.cinemaRepo = cinemaRepo;
        this.screeningRepo = screeningRepo;
    }

    @GetMapping("/mias")
    @Transactional(readOnly = true)
    public ResponseEntity<?> mias(@AuthenticationPrincipal UserDetails ud) {
        User u = userRepository.findByEmail(ud.getUsername()).orElse(null);
        if (u == null) return ResponseEntity.status(403).body(Map.of("message", "Solo para usuarios de Cinemarketer."));

        List<CinemaVisit> visitas = visitRepo.findByUserIdOrderByVisitedAtDesc(u.getId());
        Map<Long, List<CinemaVisit>> porCine = visitas.stream()
                .collect(Collectors.groupingBy(CinemaVisit::getCinemaId, LinkedHashMap::new, Collectors.toList()));

        List<Map<String, Object>> cines = new ArrayList<>();
        for (Map.Entry<Long, List<CinemaVisit>> e : porCine.entrySet()) {
            Cinema c = cinemaRepo.findById(e.getKey()).orElse(null);
            if (c == null) continue;
            List<Map<String, Object>> ultimas = new ArrayList<>();
            for (CinemaVisit v : e.getValue().stream().limit(3).toList()) {
                ManualScreening s = v.getScreeningId() == null ? null : screeningRepo.findById(v.getScreeningId()).orElse(null);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("pelicula", s == null || s.getMovie() == null ? "" : s.getMovie().getTitle());
                m.put("fecha", v.getVisitedAt().toLocalDate().toString());
                m.put("hora", v.getVisitedAt().toLocalTime().toString().substring(0, 5));
                ultimas.add(m);
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("nombre", c.getName());
            m.put("logoUrl", c.getLogoUrl());
            m.put("visitas", e.getValue().size());
            m.put("ultimaVisita", e.getValue().get(0).getVisitedAt().toLocalDate().toString());
            m.put("ultimas", ultimas);
            cines.add(m);
        }
        return ResponseEntity.ok(Map.of("total", visitas.size(), "cines", cines));
    }
}