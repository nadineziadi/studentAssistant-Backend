package com.example.plagiat.repository;

import com.example.plagiat.entity.ThesisPlagiarismReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ThesisPlagiarismReportRepository extends JpaRepository<ThesisPlagiarismReport, Long> {
    Optional<ThesisPlagiarismReport> findByThesisId(Long thesisId);

    Optional<ThesisPlagiarismReport> findTopByThesisIdOrderByCheckedAtDesc(Long thesisId);


}
