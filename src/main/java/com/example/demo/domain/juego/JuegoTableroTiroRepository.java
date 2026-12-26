package com.example.demo.domain.juego;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface JuegoTableroTiroRepository extends JpaRepository<JuegoTableroTiro, Long> {

    // Tiros del cupo usados en la partida de un día (los extra no cuentan).
    long countByIntentoIdAndExtraFalse(Long intentoId);

    long countByCampaniaIdAndParticipanteId(Long campaniaId, Long participanteId);

    Optional<JuegoTableroTiro> findByRespuestaId(Long respuestaId);

    // Historial de un jugador, en orden (para reclamos y para el admin).
    List<JuegoTableroTiro> findByCampaniaIdAndParticipanteIdOrderByNumeroAsc(Long campaniaId, Long participanteId);
}
