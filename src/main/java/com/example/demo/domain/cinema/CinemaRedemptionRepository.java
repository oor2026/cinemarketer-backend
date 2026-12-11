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


    /** Pasa un canje de PENDIENTE a ENTREGADO en una sola operación. Devuelve 1 si lo logró, 0 si ya no estaba pendiente. */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update CinemaRedemption r set r.status = :nuevo, r.deliveredAt = :cuando, "
            + "r.deliveredBy = :staff, r.deliveryScreeningId = :funcion "
            + "where r.id = :id and r.userId = :user and r.cinemaId = :cine and r.status = :actual")
    int marcarEntregado(@Param("id") Long id, @Param("user") Long user, @Param("cine") Long cine,
                        @Param("actual") CanjeEstado actual, @Param("nuevo") CanjeEstado nuevo,
                        @Param("cuando") java.time.LocalDateTime cuando, @Param("staff") Long staff,
                        @Param("funcion") Long funcion);
}