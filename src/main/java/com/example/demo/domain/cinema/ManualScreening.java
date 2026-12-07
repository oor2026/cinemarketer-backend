package com.example.demo.domain.cinema;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Función cargada a mano. Se sirve directo desde la base (sin caché de 30 min del scraper). */
@Entity
@Table(name = "manual_screenings")
@Getter
@Setter
@NoArgsConstructor
public class ManualScreening {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cinema_id", nullable = false)
    private Cinema cinema;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "movie_id", nullable = false)
    private ManualMovie movie;

    @Column(name = "screening_date", nullable = false)
    private LocalDate screeningDate;

    @Column(name = "screening_time", nullable = false)
    private LocalTime screeningTime;

    /** "2D" o "3D". */
    @Column(nullable = false, length = 10)
    private String format;

    /** "Castellano" o "Subtitulada". */
    @Column(nullable = false, length = 30)
    private String language;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}