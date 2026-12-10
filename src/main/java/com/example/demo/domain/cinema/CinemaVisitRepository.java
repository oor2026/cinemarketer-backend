package com.example.demo.domain.cinema;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CinemaVisitRepository extends JpaRepository<CinemaVisit, Long> {
    boolean existsByUserIdAndScreeningId(Long userId, Long screeningId);
    long countByUserIdAndCinemaId(Long userId, Long cinemaId);
    long countByCinemaId(Long cinemaId);
    long countByCinemaIdAndVisitedAtAfter(Long cinemaId, java.time.LocalDateTime desde);
    java.util.List<CinemaVisit> findByUserIdOrderByVisitedAtDesc(Long userId);

    /** Todas las visitas de un cine con los datos de su función y película (base de las métricas). */
    @Query("""
            select new com.example.demo.domain.cinema.VisitaFila(
                v.userId, v.screeningId, s.screeningDate, s.screeningTime,
                m.id, m.title, m.genres, v.scannedBy)
            from CinemaVisit v
            join ManualScreening s on s.id = v.screeningId
            join s.movie m
            where v.cinemaId = :cinemaId
            """)
    java.util.List<VisitaFila> filasParaMetricas(@Param("cinemaId") Long cinemaId);

    /** Cines donde la persona tiene al menos una visita. */
    @Query("select distinct v.cinemaId from CinemaVisit v where v.userId = :userId")
    java.util.List<Long> cinesDeLaPersona(@Param("userId") Long userId);
}