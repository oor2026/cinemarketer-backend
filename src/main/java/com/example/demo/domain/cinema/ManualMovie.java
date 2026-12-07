package com.example.demo.domain.cinema;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/** Película cargada a mano por el admin para cines que no están en agendadecine. Paridad total con una scrapeada. */
@Entity
@Table(name = "manual_movies")
@Getter
@Setter
@NoArgsConstructor
public class ManualMovie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(name = "poster_url", nullable = false, length = 500)
    private String posterUrl;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String synopsis;

    /** Géneros separados por coma, ej. "Drama,Comedia". */
    @Column(nullable = false)
    private String genres;

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    /** Para el filtro "cine argentino". */
    @Column(nullable = false)
    private boolean argentine = false;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Transient
    public List<String> genreList() {
        if (genres == null || genres.isBlank()) return List.of();
        return Arrays.stream(genres.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}