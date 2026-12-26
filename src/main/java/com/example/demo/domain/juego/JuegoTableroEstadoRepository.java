package com.example.demo.domain.juego;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface JuegoTableroEstadoRepository extends JpaRepository<JuegoTableroEstado, Long> {

    Optional<JuegoTableroEstado> findByCampaniaIdAndParticipanteId(Long campaniaId, Long participanteId);

    // Para tirar y responder: bloquea la fila del jugador hasta el final de la
    // transacción, así dos toques seguidos (o dos pestañas) no tiran dos veces.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from JuegoTableroEstado e where e.campaniaId = :campaniaId and e.participanteId = :participanteId")
    Optional<JuegoTableroEstado> bloquear(@Param("campaniaId") Long campaniaId,
                                         @Param("participanteId") Long participanteId);

    // Todos los jugadores de la campaña: con esto se arma el ranking.
    List<JuegoTableroEstado> findByCampaniaId(Long campaniaId);

    // Cuántos jugadores eligieron un personaje (si alguno lo eligió, no se puede borrar).
    long countByCampaniaIdAndPersonajeId(Long campaniaId, Long personajeId);
}
