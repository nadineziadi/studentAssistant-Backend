package com.example.plagiat.service;

import com.example.plagiat.dto.BatchSimilarityResponse;
import com.example.plagiat.dto.DetailedSimilarityResponse;
import com.example.plagiat.dto.EmbeddingResponse;
import com.example.plagiat.entity.Thesis;
import com.example.plagiat.entity.ThesisPlagiarismMatch;
import com.example.plagiat.entity.ThesisPlagiarismReport;
import com.example.plagiat.repository.ThesisPlagiarismReportRepository;
import com.example.plagiat.repository.ThesisRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ThesisPlagiarismService {
    private final ThesisRepository thesisRepository;
    private final ThesisPlagiarismReportRepository reportRepository;
    private final PythonModelClient pythonClient;
    private final PdfExtractionService pdfService;

    @Transactional
    public Thesis uploadThesis(Long userId, String username, MultipartFile file) throws IOException {
        String content = pdfService.extractTextFromPdf(file);

        // Get embedding
        EmbeddingResponse embeddingResp = pythonClient.getEmbedding(content);

        Thesis thesis = new Thesis();
        thesis.setUserId(userId);
        thesis.setUsername(username);
        thesis.setTitle(file.getOriginalFilename().replace(".pdf", ""));
        thesis.setContent(content);
        thesis.setEmbedding(convertEmbeddingToJson(embeddingResp.getEmbedding()));
        thesis.setFileName(file.getOriginalFilename());
        thesis.setUploadedAt(LocalDateTime.now());

        return thesisRepository.save(thesis);
    }

    @Transactional
    public ThesisPlagiarismReport checkThesisPlagiarism(Long thesisId) {
        Thesis thesis = thesisRepository.findById(thesisId)
                .orElseThrow(() -> new RuntimeException("Thesis not found"));

        // Delete existing report
        reportRepository.findByThesisId(thesisId).ifPresent(existingReport -> {
            reportRepository.delete(existingReport);
            reportRepository.flush();
        });

        // Get ALL other theses
        List<Thesis> allTheses = thesisRepository.findAll();
        List<Thesis> otherTheses = allTheses.stream()
                .filter(t -> !t.getId().equals(thesisId))
                .toList();

        ThesisPlagiarismReport report = new ThesisPlagiarismReport();
        report.setThesis(thesis);
        report.setThesisId(thesisId);
        report.setCheckedAt(LocalDateTime.now());

        if (otherTheses.isEmpty()) {
            report.setOverallSimilarityScore(0.0);
            report.setStatus("No other theses to compare");
            report.setMatches(new ArrayList<>());
            return reportRepository.save(report);
        }

        // CHANGED: Use detailed similarity instead of batch similarity
        List<ThesisPlagiarismMatch> matches = new ArrayList<>();
        double maxSimilarity = 0.0;

        for (Thesis otherThesis : otherTheses) {
            // Use the improved detailed similarity algorithm
            DetailedSimilarityResponse detailedSim = pythonClient.getDetailedSimilarity(
                    thesis.getContent(),
                    otherThesis.getContent(),
                    0.60  // Use 0.60 threshold for initial check (catches more matches)
            );

            // CHANGED: Use AVERAGE similarity instead of max
            double averageSimilarity = detailedSim.getAverageSimilarity();

            // Only create a match if AVERAGE similarity is above 0.50 (50%)
            if (averageSimilarity > 0.50) {
                ThesisPlagiarismMatch match = new ThesisPlagiarismMatch();
                match.setReport(report);
                match.setMatchedThesisId(otherThesis.getId());
                match.setMatchedThesisTitle(otherThesis.getTitle());
                match.setMatchedStudentId(otherThesis.getUsername());
                match.setSimilarityScore(averageSimilarity);  // Store average, not max
                matches.add(match);

                maxSimilarity = Math.max(maxSimilarity, averageSimilarity);
            }
        }

        report.setMatches(matches);
        report.setOverallSimilarityScore(maxSimilarity);
        report.setStatus("Plagiarism check completed");

        // NEW: Update the thesis itself with the score
        thesis.setLastCheckScore(maxSimilarity);
        thesis.setLastCheckedAt(LocalDateTime.now());
        thesisRepository.save(thesis);
        return reportRepository.save(report);
    }

    /**
     * Get detailed chunk-by-chunk analysis between two theses
     * Uses a higher threshold (0.75) for the detailed view
     */
    public DetailedSimilarityResponse getDetailedAnalysis(Long thesisId1, Long thesisId2) {
        Thesis thesis1 = thesisRepository.findById(thesisId1)
                .orElseThrow(() -> new RuntimeException("Thesis 1 not found"));
        Thesis thesis2 = thesisRepository.findById(thesisId2)
                .orElseThrow(() -> new RuntimeException("Thesis 2 not found"));

        // Use 0.75 threshold for detailed analysis (stricter)
        return pythonClient.getDetailedSimilarity(
                thesis1.getContent(),
                thesis2.getContent(),
                0.70  // Higher threshold for detailed view
        );
    }

    public List<Thesis> getUserTheses(Long userId) {
        return thesisRepository.findByUserId(userId);
    }

    public Optional<ThesisPlagiarismReport> getThesisReport(Long thesisId) {
        return reportRepository.findByThesisId(thesisId);
    }

    private String convertEmbeddingToJson(List<Double> embedding) {
        try {
            return new ObjectMapper().writeValueAsString(embedding);
        } catch (Exception e) {
            throw new RuntimeException("Error converting embedding", e);
        }
    }

    private List<Double> parseEmbedding(String embeddingJson) {
        try {
            return new ObjectMapper().readValue(embeddingJson,
                    new TypeReference<List<Double>>() {});
        } catch (Exception e) {
            throw new RuntimeException("Error parsing embedding", e);
        }
    }
}