package com.example.demo.domain.juego;

import jakarta.persistence.*;

import java.util.Set;

/**
 * Un casillero especial del tablero. Los casilleros que no están en esta
 * tabla son comunes (no hacen nada). Nunca hay especiales en la salida (0)
 * ni en la meta (N).
 *
 * Tipos y qué significa "valor":
 *   SUMA          → suma "valor" puntos
 *   RESTA         → resta "valor" puntos (el total nunca baja de 0)
 *   AVANZA        → adelanta "valor" casilleros
 *   RETROCEDE     → retrocede "valor" casilleros (nunca antes de la salida)
 *   PREGUNTA      → pregunta con tiempo: si acierta suma "valor" puntos; si se equivoca, nada
 *   TIRA_DE_NUEVO → un tiro extra que no descuenta del cupo del día ("valor" no se usa)
 */
@Entity
@Table(name = "juego_tablero_casilleros")
public class JuegoTableroCasillero {

    public static final String SUMA = "SUMA";
    public static final String RESTA = "RESTA";
    public static final String AVANZA = "AVANZA";
    public static final String RETROCEDE = "RETROCEDE";
    public static final String PREGUNTA = "PREGUNTA";
    public static final String TIRA_DE_NUEVO = "TIRA_DE_NUEVO";

    public static final Set<String> TIPOS = Set.of(SUMA, RESTA, AVANZA, RETROCEDE, PREGUNTA, TIRA_DE_NUEVO);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "campania_id", nullable = false)
    private Long campaniaId;

    @Column(nullable = false)
    private Integer posicion;

    @Column(nullable = false, length = 15)
    private String tipo;

    @Column(nullable = false)
    private Integer valor = 0;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCampaniaId() { return campaniaId; }
    public void setCampaniaId(Long campaniaId) { this.campaniaId = campaniaId; }
    public Integer getPosicion() { return posicion; }
    public void setPosicion(Integer posicion) { this.posicion = posicion; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public Integer getValor() { return valor; }
    public void setValor(Integer valor) { this.valor = valor; }
}
