package com.example.demo.domain.cinema;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CinemaPrizeRepository extends JpaRepository<CinemaPrize, Long> {
    List<CinemaPrize> findByCinemaIdOrderByVisitsRequiredAsc(Long cinemaId);
    List<CinemaPrize> findByCinemaIdAndActiveTrueOrderByVisitsRequiredAsc(Long cinemaId);

    /** Trae el premio bloqueándolo hasta terminar la transacción: dos canjes a la vez no se pisan. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from CinemaPrize p where p.id = :id")
    Optional<CinemaPrize> bloquear(@Param("id") Long id);
}