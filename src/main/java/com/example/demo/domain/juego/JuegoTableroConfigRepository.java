package com.example.demo.domain.juego;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface JuegoTableroConfigRepository extends JpaRepository<JuegoTableroConfig, Long> {
}
