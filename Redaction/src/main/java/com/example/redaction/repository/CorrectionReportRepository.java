package com.example.redaction.repository;

import com.example.redaction.entity.CorrectionReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface CorrectionReportRepository extends JpaRepository<CorrectionReport, Long> {
    Optional<CorrectionReport> findByDocumentId(Long documentId);
}