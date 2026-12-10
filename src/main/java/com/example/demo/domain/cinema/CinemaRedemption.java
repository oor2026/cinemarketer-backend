package com.example.demo.domain.cinema;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Un canje: una persona cambió visitas por un premio. Guarda una copia de los datos del premio al momento. */
@Entity
@Table(name = "cinema_redemptions")
@Getter
@Setter
@NoArgsConstructor
public class CinemaRedemption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "cinema_id", nullable = false)
    private Long cinemaId;

    @Column(name = "prize_id", nullable = false)
    private Long prizeId;

    @Column(name = "prize_name", nullable = false, length = 120)
    private String prizeName;

    @Column(name = "visits_used", nullable = false)
    private int visitsUsed;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CanjeEstado status = CanjeEstado.PENDIENTE;

    @Column(name = "reference_value", precision = 12, scale = 2)
    private BigDecimal referenceValue;

    @Column(name = "covered_percent", nullable = false)
    private int coveredPercent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Vacío mientras el cine no defina un plazo de vencimiento. */
    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    /** Cuenta del personal que validó la entrega. */
    @Column(name = "delivered_by")
    private Long deliveredBy;

    @Column(name = "delivery_screening_id")
    private Long deliveryScreeningId;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}