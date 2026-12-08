package com.example.demo.domain.cinema;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CinemaVisitRepository extends JpaRepository<CinemaVisit, Long> {
    boolean existsByUserIdAndScreeningId(Long userId, Long screeningId);
    long countByUserIdAndCinemaId(Long userId, Long cinemaId);
    long countByCinemaId(Long cinemaId);
    long countByCinemaIdAndVisitedAtAfter(Long cinemaId, java.time.LocalDateTime desde);
    java.util.List<CinemaVisit> findByUserIdOrderByVisitedAtDesc(Long userId);
}