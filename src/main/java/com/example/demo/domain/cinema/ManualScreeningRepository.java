package com.example.demo.domain.cinema;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ManualScreeningRepository extends JpaRepository<ManualScreening, Long> {

    /** Funciones activas desde una fecha, con cine y película ya cargados (los usa el puente con la cartelera). */
    @Query("""
            SELECT s FROM ManualScreening s
            JOIN FETCH s.cinema c
            JOIN FETCH s.movie m
            WHERE s.active = true AND m.active = true AND c.active = true
              AND s.screeningDate >= :desde
            ORDER BY s.screeningDate, s.screeningTime
            """)
    List<ManualScreening> findActivasDesde(@Param("desde") LocalDate desde);

    List<ManualScreening> findByCinemaIdAndScreeningDateBetweenOrderByScreeningDateAscScreeningTimeAsc(
            Long cinemaId, LocalDate desde, LocalDate hasta);

    long countByMovieId(Long movieId);

    boolean existsByCinemaIdAndMovieIdAndScreeningDateAndScreeningTime(
            Long cinemaId, Long movieId, LocalDate fecha, java.time.LocalTime hora);

    /** Funciones activas de un cine en un día, con la película ya cargada (para la ventana de la puerta). */
    @Query("""
            SELECT s FROM ManualScreening s JOIN FETCH s.movie
            WHERE s.cinema.id = :cinemaId AND s.screeningDate = :fecha AND s.active = true
            """)
    List<ManualScreening> findActivasDelDia(@Param("cinemaId") Long cinemaId, @Param("fecha") LocalDate fecha);
}