package com.example.demo.domain.cinema;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CineStaffRepository extends JpaRepository<CineStaff, Long> {
    Optional<CineStaff> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<CineStaff> findByCinemaIdOrderByNameAsc(Long cinemaId);
}