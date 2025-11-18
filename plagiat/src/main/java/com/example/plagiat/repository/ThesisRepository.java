package com.example.plagiat.repository;

import com.example.plagiat.entity.Thesis;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ThesisRepository extends JpaRepository<Thesis, Long> {
    List<Thesis> findByUserId(Long userId);
    Optional<Thesis> findById(Long id);
}
