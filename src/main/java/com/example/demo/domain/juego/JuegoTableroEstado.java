package com.example.demo.domain.juego;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Dónde está cada jugador en el tablero y cuántos puntos lleva.
 * Una fila por participante y campaña. Con esto se arma el ranking.
 */
@Entity
@Table(name = "juego_tablero_estado")
public class JuegoTableroEstado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campania_id", nullable = false)
    private Long campaniaId;

    @Column(name = "participante_id", nullable = false)
    private Long participanteId;

    @Column(nullable = false)
    private Integer posicion = 0;

    @Column(nullable = false)
    private Integer puntos = 0;

    // Tiros del cupo diario usados en toda la campaña (los extra no cuentan).
    @Column(nullable = false)
    private Integer tiros = 0;

    // Tiros extra ganados con "Tirá de nuevo" que todavía no se usaron.
    @Column(name = "tiros_extra", nullable = false)
    private Integer tirosExtra = 0;

    // La pregunta que tiene en pantalla (juego_respuestas.id). Mientras haya una, no puede tirar.
    @Column(name = "respuesta_pendiente_id")
    private Long respuestaPendienteId;

    // El personaje (ficha) que eligió al empezar. Queda fijo toda la campaña.
    @Column(name = "personaje_id")
    private Long personajeId;

    @Column(name = "meta_at")
    private LocalDateTime metaAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public boolean llegoALaMeta() { return metaAt != null; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCampaniaId() { return campaniaId; }
    public void setCampaniaId(Long campaniaId) { this.campaniaId = campaniaId; }
    public Long getParticipanteId() { return participanteId; }
    public void setParticipanteId(Long participanteId) { this.participanteId = participanteId; }
    public Integer getPosicion() { return posicion; }
    public void setPosicion(Integer posicion) { this.posicion = posicion; }
    public Integer getPuntos() { return puntos; }
    public void setPuntos(Integer puntos) { this.puntos = puntos; }
    public Integer getTiros() { return tiros; }
    public void setTiros(Integer tiros) { this.tiros = tiros; }
    public Integer getTirosExtra() { return tirosExtra; }
    public void setTirosExtra(Integer tirosExtra) { this.tirosExtra = tirosExtra; }
    public Long getRespuestaPendienteId() { return respuestaPendienteId; }
    public void setRespuestaPendienteId(Long respuestaPendienteId) { this.respuestaPendienteId = respuestaPendienteId; }
    public Long getPersonajeId() { return personajeId; }
    public void setPersonajeId(Long personajeId) { this.personajeId = personajeId; }
    public LocalDateTime getMetaAt() { return metaAt; }
    public void setMetaAt(LocalDateTime metaAt) { this.metaAt = metaAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
