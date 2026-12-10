package com.example.demo.domain.cinema;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Un premio que un cine da a cambio de visitas. Nace inactivo. */
@Entity
@Table(name = "cinema_prizes")
@Getter
@Setter
@NoArgsConstructor
public class CinemaPrize {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cinema_id", nullable = false)
    private Long cinemaId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 300)
    private String description;

    @Column(name = "visits_required", nullable = false)
    private int visitsRequired;

    /** Valor de referencia de la entrada (para el informe de coparticipación). */
    @Column(name = "reference_value", precision = 12, scale = 2)
    private BigDecimal referenceValue;

    /** Porcentaje del valor que cubre Cinemarketer. */
    @Column(name = "covered_percent", nullable = false)
    private int coveredPercent;

    @Column(nullable = false)
    private boolean active = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}