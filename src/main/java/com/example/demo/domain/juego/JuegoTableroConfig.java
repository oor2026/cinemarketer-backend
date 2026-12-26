package com.example.demo.domain.juego;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Configuración de una campaña de tipo TABLERO (una fila por campaña).
 * El tablero es el mismo para todos: casilleros, tiros por día y bonus de meta.
 * La imagen, los sonidos y el estilo (tema, colores, fondo, salida y meta) son
 * estética: se pueden cambiar aunque la campaña haya empezado.
 */
@Entity
@Table(name = "juego_tablero_config")
public class JuegoTableroConfig {

    public static final int MAX_CASILLEROS = 100;
    public static final String TEMA_OSCURO = "OSCURO";
    public static final String TEMA_CLARO = "CLARO";

    @Id
    @Column(name = "campania_id")
    private Long campaniaId;

    // La meta es el casillero N; se sale del casillero 0.
    @Column(nullable = false)
    private Integer casilleros = 40;

    @Column(name = "tiros_por_dia", nullable = false)
    private Integer tirosPorDia = 3;

    @Column(name = "bonus_meta", nullable = false)
    private Integer bonusMeta = 50;

    @Column(name = "imagen_url", length = 500)
    private String imagenUrl;

    @Column(name = "sonido_acierto_url", length = 500)
    private String sonidoAciertoUrl;

    @Column(name = "sonido_error_url", length = 500)
    private String sonidoErrorUrl;

    @Column(name = "sonido_fondo_url", length = 500)
    private String sonidoFondoUrl;

    // Estilo de la página del juego (el "alrededor" del tablero).
    @Column(nullable = false, length = 10)
    private String tema = TEMA_OSCURO;

    // Colores en formato #RRGGBB. Vacíos = los de Cinemarketer.
    @Column(name = "fondo_color", length = 7)
    private String fondoColor;

    @Column(name = "acento_color", length = 7)
    private String acentoColor;

    @Column(name = "fondo_imagen_url", length = 500)
    private String fondoImagenUrl;

    // Imágenes de los casilleros de salida y meta (vacías = íconos por defecto).
    @Column(name = "salida_imagen_url", length = 500)
    private String salidaImagenUrl;

    @Column(name = "meta_imagen_url", length = 500)
    private String metaImagenUrl;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        updatedAt = LocalDateTime.now();
    }

    public Long getCampaniaId() { return campaniaId; }
    public void setCampaniaId(Long campaniaId) { this.campaniaId = campaniaId; }
    public Integer getCasilleros() { return casilleros; }
    public void setCasilleros(Integer casilleros) { this.casilleros = casilleros; }
    public Integer getTirosPorDia() { return tirosPorDia; }
    public void setTirosPorDia(Integer tirosPorDia) { this.tirosPorDia = tirosPorDia; }
    public Integer getBonusMeta() { return bonusMeta; }
    public void setBonusMeta(Integer bonusMeta) { this.bonusMeta = bonusMeta; }
    public String getImagenUrl() { return imagenUrl; }
    public void setImagenUrl(String imagenUrl) { this.imagenUrl = imagenUrl; }
    public String getSonidoAciertoUrl() { return sonidoAciertoUrl; }
    public void setSonidoAciertoUrl(String sonidoAciertoUrl) { this.sonidoAciertoUrl = sonidoAciertoUrl; }
    public String getSonidoErrorUrl() { return sonidoErrorUrl; }
    public void setSonidoErrorUrl(String sonidoErrorUrl) { this.sonidoErrorUrl = sonidoErrorUrl; }
    public String getSonidoFondoUrl() { return sonidoFondoUrl; }
    public void setSonidoFondoUrl(String sonidoFondoUrl) { this.sonidoFondoUrl = sonidoFondoUrl; }
    public String getTema() { return tema; }
    public void setTema(String tema) { this.tema = tema; }
    public String getFondoColor() { return fondoColor; }
    public void setFondoColor(String fondoColor) { this.fondoColor = fondoColor; }
    public String getAcentoColor() { return acentoColor; }
    public void setAcentoColor(String acentoColor) { this.acentoColor = acentoColor; }
    public String getFondoImagenUrl() { return fondoImagenUrl; }
    public void setFondoImagenUrl(String fondoImagenUrl) { this.fondoImagenUrl = fondoImagenUrl; }
    public String getSalidaImagenUrl() { return salidaImagenUrl; }
    public void setSalidaImagenUrl(String salidaImagenUrl) { this.salidaImagenUrl = salidaImagenUrl; }
    public String getMetaImagenUrl() { return metaImagenUrl; }
    public void setMetaImagenUrl(String metaImagenUrl) { this.metaImagenUrl = metaImagenUrl; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
