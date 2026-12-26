package com.example.demo.domain.juego;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface JuegoTableroCasilleroRepository extends JpaRepository<JuegoTableroCasillero, Long> {

    List<JuegoTableroCasillero> findByCampaniaIdOrderByPosicionAsc(Long campaniaId);

    long countByCampaniaIdAndTipo(Long campaniaId, String tipo);

    @Modifying
    @Query("delete from JuegoTableroCasillero c where c.campaniaId = :campaniaId")
    int borrarDeCampania(@Param("campaniaId") Long campaniaId);
}
