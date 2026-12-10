package com.example.demo.domain.cinema;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CinemaRedemptionRepository extends JpaRepository<CinemaRedemption, Long> {

    boolean existsByUserIdAndPrizeIdAndStatus(Long userId, Long prizeId, CanjeEstado status);

    List<CinemaRedemption> findByUserIdAndCinemaIdOrderByCreatedAtDesc(Long userId, Long cinemaId);

    List<CinemaRedemption> findTop200ByCinemaIdOrderByCreatedAtDesc(Long cinemaId);

    /** Visitas que una persona ya usó en canjes de un cine (todos los estados salvo el excluido). */
    @Query("select coalesce(sum(r.visitsUsed), 0) from CinemaRedemption r "
            + "where r.userId = :userId and r.cinemaId = :cinemaId and r.status <> :excluido")
    long visitasConsumidas(@Param("userId") Long userId, @Param("cinemaId") Long cinemaId,
                           @Param("excluido") CanjeEstado excluido);

    @Query("select r.userId, coalesce(sum(r.visitsUsed), 0) from CinemaRedemption r "
            + "where r.cinemaId = :cinemaId and r.status <> :excluido group by r.userId")
    List<Object[]> consumidasPorPersona(@Param("cinemaId") Long cinemaId, @Param("excluido") CanjeEstado excluido);

    @Query("select r.status, count(r) from CinemaRedemption r where r.cinemaId = :cinemaId group by r.status")
    List<Object[]> contarPorEstado(@Param("cinemaId") Long cinemaId);

    @Query("select r.prizeName, count(r) from CinemaRedemption r "
            + "where r.cinemaId = :cinemaId and r.status <> com.example.demo.domain.cinema.CanjeEstado.ANULADO "
            + "group by r.prizeName order by count(r) desc")
    List<Object[]> canjesPorPremio(@Param("cinemaId") Long cinemaId);

    java.util.List<CinemaRedemption> findByUserIdOrderByCreatedAtDesc(Long userId);
}