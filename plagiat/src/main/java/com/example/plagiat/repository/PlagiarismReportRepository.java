package com.example.plagiat.repository;

import com.example.plagiat.entity.PlagiarismReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PlagiarismReportRepository extends JpaRepository<PlagiarismReport, Long> {
    Optional<PlagiarismReport> findByEssayId(Long essayId);

    // Returns List - for deleting all reports for an essay
    List<PlagiarismReport> findAllByEssayId(Long essayId);

    // Alternative: Delete all reports by essay ID directly
    void deleteAllByEssayId(Long essayId);

}
