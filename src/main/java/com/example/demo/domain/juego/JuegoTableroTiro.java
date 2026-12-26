package com.example.demo.domain.juego;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Registro de cada tiro: qué salió en el dado, de dónde a dónde se movió,
 * qué casillero tocó y cuántos puntos dio. Con esto se puede reconstruir
 * la partida de cualquier jugador ante un reclamo.
 */
@Entity
@Table(name = "juego_tablero_tiros")
public class JuegoTableroTiro {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campania_id", nullable = false)
    private Long campaniaId;

    @Column(name = "participante_id", nullable = false)
    private Long participanteId;

    // La partida del día (juego_intentos): el cupo diario se cuenta por intento.
    @Column(name = "intento_id", nullable = false)
    private Long intentoId;

    // Número de tiro del jugador en toda la campaña (1, 2, 3...).
    @Column(nullable = false)
    private Integer numero;

    // true si fue un tiro extra ("Tirá de nuevo"): no descuenta del cupo.
    @Column(nullable = false)
    private Boolean extra = false;

    @Column(nullable = false)
    private Integer dado;

    @Column(nullable = false)
    private Integer desde;

    // El casillero donde cayó con el dado (antes del efecto).
    @Column(name = "cae_en", nullable = false)
    private Integer caeEn;

    // Dónde quedó al final (después de avanzar o retroceder).
    @Column(nullable = false)
    private Integer hasta;

    // Tipo y valor del casillero especial donde cayó (null si era común o la meta).
    @Column(name = "tipo_casillero", length = 15)
    private String tipoCasillero;

    @Column(name = "valor_casillero")
    private Integer valorCasillero;

    // Puntos que efectivamente sumó o restó este tiro (incluye el bonus de meta y la pregunta).
    @Column(nullable = false)
    private Integer puntos = 0;

    @Column(nullable = false)
    private Boolean meta = false;

    // Si cayó en una pregunta: la respuesta (juego_respuestas.id).
    @Column(name = "respuesta_id")
    private Long respuestaId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCampaniaId() { return campaniaId; }
    public void setCampaniaId(Long campaniaId) { this.campaniaId = campaniaId; }
    public Long getParticipanteId() { return participanteId; }
    public void setParticipanteId(Long participanteId) { this.participanteId = participanteId; }
    public Long getIntentoId() { return intentoId; }
    public void setIntentoId(Long intentoId) { this.intentoId = intentoId; }
    public Integer getNumero() { return numero; }
    public void setNumero(Integer numero) { this.numero = numero; }
    public Boolean getExtra() { return extra; }
    public void setExtra(Boolean extra) { this.extra = extra; }
    public Integer getDado() { return dado; }
    public void setDado(Integer dado) { this.dado = dado; }
    public Integer getDesde() { return desde; }
    public void setDesde(Integer desde) { this.desde = desde; }
    public Integer getCaeEn() { return caeEn; }
    public void setCaeEn(Integer caeEn) { this.caeEn = caeEn; }
    public Integer getHasta() { return hasta; }
    public void setHasta(Integer hasta) { this.hasta = hasta; }
    public String getTipoCasillero() { return tipoCasillero; }
    public void setTipoCasillero(String tipoCasillero) { this.tipoCasillero = tipoCasillero; }
    public Integer getValorCasillero() { return valorCasillero; }
    public void setValorCasillero(Integer valorCasillero) { this.valorCasillero = valorCasillero; }
    public Integer getPuntos() { return puntos; }
    public void setPuntos(Integer puntos) { this.puntos = puntos; }
    public Boolean getMeta() { return meta; }
    public void setMeta(Boolean meta) { this.meta = meta; }
    public Long getRespuestaId() { return respuestaId; }
    public void setRespuestaId(Long respuestaId) { this.respuestaId = respuestaId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
