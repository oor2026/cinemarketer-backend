package com.example.demo.domain.juego;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface JuegoTableroPersonajeRepository extends JpaRepository<JuegoTableroPersonaje, Long> {

    List<JuegoTableroPersonaje> findByCampaniaIdOrderByOrdenAscIdAsc(Long campaniaId);

    long countByCampaniaId(Long campaniaId);

    Optional<JuegoTableroPersonaje> findByIdAndCampaniaId(Long id, Long campaniaId);
}
