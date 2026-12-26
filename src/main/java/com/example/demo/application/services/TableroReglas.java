package com.example.demo.application.services;

import com.example.demo.application.services.JuegoAdminService.JuegoException;
import com.example.demo.domain.juego.JuegoTableroCasillero;

import java.util.*;

/**
 * Reglas del juego de tablero que no dependen de la base: moverse, aplicar
 * el efecto de un casillero y repartir los casilleros especiales.
 * Están separadas del servicio para poder probarlas solas.
 */
public final class TableroReglas {

    public static final int CARAS_DADO = 6;

    private TableroReglas() {}

    // Mueve "pasos" casilleros (negativo = retrocede) sin salirse del tablero.
    public static int mover(int desde, int pasos, int meta) {
        return Math.max(0, Math.min(meta, desde + pasos));
    }

    // Puntos después de sumar o restar: el total nunca baja de 0.
    public static int puntosDespues(int puntos, int delta) {
        return Math.max(0, puntos + delta);
    }

    // Lo que hace un casillero al caer en él, sin contar la pregunta (que se resuelve al responder).
    public record Efecto(int hasta, int deltaPuntosPedido, boolean tiroExtra, boolean pregunta) {}

    public static Efecto efecto(int caeEn, int meta, String tipo, int valor) {
        if (tipo == null) return new Efecto(caeEn, 0, false, false);
        return switch (tipo) {
            case JuegoTableroCasillero.SUMA -> new Efecto(caeEn, valor, false, false);
            case JuegoTableroCasillero.RESTA -> new Efecto(caeEn, -valor, false, false);
            case JuegoTableroCasillero.AVANZA -> new Efecto(mover(caeEn, valor, meta), 0, false, false);
            case JuegoTableroCasillero.RETROCEDE -> new Efecto(mover(caeEn, -valor, meta), 0, false, false);
            case JuegoTableroCasillero.TIRA_DE_NUEVO -> new Efecto(caeEn, 0, true, false);
            case JuegoTableroCasillero.PREGUNTA -> new Efecto(caeEn, 0, false, true);
            default -> new Efecto(caeEn, 0, false, false);
        };
    }

    // Rango válido del valor según el tipo.
    public static void validarValor(String tipo, Integer valor) {
        if (!JuegoTableroCasillero.TIPOS.contains(tipo)) throw new JuegoException(400, "Tipo de casillero desconocido: " + tipo);
        if (JuegoTableroCasillero.TIRA_DE_NUEVO.equals(tipo)) return;
        boolean movimiento = JuegoTableroCasillero.AVANZA.equals(tipo) || JuegoTableroCasillero.RETROCEDE.equals(tipo);
        int max = movimiento ? 20 : 1000;
        if (valor == null || valor < 1 || valor > max) {
            throw new JuegoException(400, (movimiento ? "Los casilleros que avanzan o retroceden mueven de 1 a 20 lugares"
                    : "Los puntos de un casillero van de 1 a 1000"));
        }
    }

    /**
     * Reparte los casilleros especiales al azar entre 1 y meta-1 (nunca en la
     * salida ni en la meta). "pedidos" es tipo → cantidad.
     * Devuelve posición → tipo, ordenado por posición.
     */
    public static SortedMap<Integer, String> repartir(int meta, Map<String, Integer> pedidos, Random random) {
        int total = pedidos.values().stream().mapToInt(Integer::intValue).sum();
        int lugares = meta - 1;
        if (total > lugares) {
            throw new JuegoException(400, "Pediste " + total + " casilleros especiales y el tablero tiene "
                    + lugares + " lugares libres (sin contar la salida y la meta)");
        }
        List<Integer> posiciones = new ArrayList<>();
        for (int i = 1; i < meta; i++) posiciones.add(i);
        Collections.shuffle(posiciones, random);

        SortedMap<Integer, String> salida = new TreeMap<>();
        int k = 0;
        // Orden fijo de tipos para que con la misma semilla salga lo mismo.
        for (String tipo : new TreeSet<>(pedidos.keySet())) {
            for (int j = 0; j < pedidos.get(tipo); j++) salida.put(posiciones.get(k++), tipo);
        }
        return salida;
    }
}
