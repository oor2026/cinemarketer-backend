package com.example.demo.domain.cinema;

import java.time.LocalDate;
import java.time.LocalTime;

/** Una visita junto con los datos de su función y película; sirve para calcular métricas. */
public record VisitaFila(Long userId, Long screeningId, LocalDate fecha, LocalTime hora,
                         Long movieId, String pelicula, String generos, Long scannedBy) {}