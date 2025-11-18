package com.example.plagiat.controller;

import com.example.plagiat.dto.DetailedSimilarityResponse;
import com.example.plagiat.entity.Thesis;
import com.example.plagiat.entity.ThesisPlagiarismReport;
import com.example.plagiat.repository.ThesisPlagiarismReportRepository;
import com.example.plagiat.repository.ThesisRepository;
import com.example.plagiat.service.JwtUtil;
import com.example.plagiat.service.ThesisPlagiarismService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/thesis")
@RequiredArgsConstructor
public class ThesisController {
    private final ThesisPlagiarismService service;
    private final JwtUtil jwtUtil;
    private final ThesisRepository thesisRepository;
    private final ThesisPlagiarismReportRepository reportRepository;

    private Long getCurrentUserIdFromToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            return jwtUtil.extractUserId(token);
        }
        return null;
    }

    private String getCurrentUsernameFromToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            return jwtUtil.extractUsername(token);
        }
        return null;
    }

    @PostMapping("/upload")
    public ResponseEntity<Thesis> uploadThesis(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest httpRequest) throws IOException {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        String username = getCurrentUsernameFromToken(httpRequest);

        if (userId == null || username == null) {
            return ResponseEntity.status(401).build();
        }

        Thesis thesis = service.uploadThesis(userId, username, file);
        return ResponseEntity.ok(thesis);
    }

    @PostMapping("/{thesisId}/check")
    public ResponseEntity<ThesisPlagiarismReport> checkPlagiarism(
            @PathVariable Long thesisId,
            HttpServletRequest httpRequest) {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        ThesisPlagiarismReport report = service.checkThesisPlagiarism(thesisId);
        return ResponseEntity.ok(report);
    }

    @GetMapping("/my-theses")
    public ResponseEntity<List<Thesis>> getMyTheses(HttpServletRequest httpRequest) {
        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        return ResponseEntity.ok(service.getUserTheses(userId));
    }

    // NEW: Delete thesis endpoint
    @DeleteMapping("/{thesisId}")
    public ResponseEntity<Void> deleteThesis(
            @PathVariable Long thesisId,
            HttpServletRequest httpRequest) {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        Thesis thesis = thesisRepository.findById(thesisId)
                .orElseThrow(() -> new RuntimeException("Thesis not found"));

        // Verify ownership
        if (!thesis.getUserId().equals(userId)) {
            return ResponseEntity.status(403).build();
        }

        // Delete report first (if exists) due to foreign key
        reportRepository.findByThesisId(thesisId).ifPresent(reportRepository::delete);

        // Delete thesis
        thesisRepository.delete(thesis);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{thesisId}/report")
    public ResponseEntity<ThesisPlagiarismReport> getReport(
            @PathVariable Long thesisId,
            HttpServletRequest httpRequest) {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        return service.getThesisReport(thesisId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * NEW: Get detailed chunk-by-chunk analysis between two theses
     */
    @GetMapping("/detailed-analysis")
    public ResponseEntity<DetailedSimilarityResponse> getDetailedAnalysis(
            @RequestParam Long thesisId1,
            @RequestParam Long thesisId2,
            HttpServletRequest httpRequest) {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        DetailedSimilarityResponse analysis = service.getDetailedAnalysis(thesisId1, thesisId2);
        return ResponseEntity.ok(analysis);
    }
}
