package com.example.demo.domain.cinema;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Una visita: una persona estuvo en una función de un cine (se registra al escanear su credencial en la puerta). */
@Entity
@Table(name = "cinema_visits",
        uniqueConstraints = @UniqueConstraint(name = "uq_visit_user_screening", columnNames = {"user_id", "screening_id"}))
@Getter
@Setter
@NoArgsConstructor
public class CinemaVisit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "cinema_id", nullable = false)
    private Long cinemaId;

    @Column(name = "screening_id", nullable = false)
    private Long screeningId;

    /** Cuenta del personal que escaneó (null si entró por el enlace de puerta). */
    @Column(name = "scanned_by")
    private Long scannedBy;

    @Column(name = "visited_at", nullable = false, updatable = false)
    private LocalDateTime visitedAt;

    @PrePersist
    protected void onCreate() {
        visitedAt = LocalDateTime.now();
    }
}