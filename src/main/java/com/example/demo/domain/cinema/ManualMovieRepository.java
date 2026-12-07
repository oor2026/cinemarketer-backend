package com.example.demo.domain.cinema;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ManualMovieRepository extends JpaRepository<ManualMovie, Long> {
    List<ManualMovie> findByActiveTrueOrderByTitleAsc();
    Optional<ManualMovie> findFirstByTitleIgnoreCaseAndActiveTrue(String title);
}