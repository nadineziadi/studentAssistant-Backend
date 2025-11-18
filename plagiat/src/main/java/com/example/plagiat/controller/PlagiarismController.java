package com.example.plagiat.controller;

import com.example.plagiat.dto.EssaySubmissionRequest;
import com.example.plagiat.dto.PlagiarismCheckResponse;
import com.example.plagiat.entity.Essay;
import com.example.plagiat.entity.PlagiarismReport;
import com.example.plagiat.repository.EssayRepository;
import com.example.plagiat.repository.PlagiarismReportRepository;
import com.example.plagiat.service.JwtUtil;
import com.example.plagiat.service.PlagiarismDetectionService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/plagiarism")
@RequiredArgsConstructor

public class PlagiarismController {
    private final PlagiarismDetectionService service;
    private final EssayRepository essayRepository;
    private final PlagiarismReportRepository reportRepository;
    private final JwtUtil jwtUtil; // add this


    private String getCurrentUsernameFromToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            return jwtUtil.extractUsername(token);
        }
        return null;
    }

    private Long getCurrentUserIdFromToken(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            return jwtUtil.extractUserId(token);
        }
        return null;
    }

    @PostMapping("/essays/submit")
    public ResponseEntity<Essay> submitEssay(@RequestBody EssaySubmissionRequest request,HttpServletRequest httpRequest) {
        String currentUsername = getCurrentUsernameFromToken(httpRequest);
        Long userId = getCurrentUserIdFromToken(httpRequest);


        if (userId == null || currentUsername == null) {
            return ResponseEntity.status(401).build();
        }

        Essay essay = service.submitEssay(request,currentUsername, userId);
        return ResponseEntity.ok(essay);
    }

    @PostMapping("/essays/{essayId}/check")
    public ResponseEntity<PlagiarismCheckResponse> checkPlagiarism(@PathVariable Long essayId, HttpServletRequest httpRequest) {
        Long currentUserId = getCurrentUserIdFromToken(httpRequest);
        if (currentUserId == null) {
            return ResponseEntity.status(401).build();
        }
        // Optional: Verify the essay belongs to the current user
        Essay essay = essayRepository.findById(essayId)
                .orElseThrow(() -> new RuntimeException("Essay not found"));

        if (!essay.getUserId().equals(currentUserId)) {
            return ResponseEntity.status(403).build();
        }

        PlagiarismCheckResponse response = service.checkPlagiarism(essayId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/essays/{essayId}/report")
    public ResponseEntity<PlagiarismReport> getReport(@PathVariable Long essayId,HttpServletRequest httpRequest) {
        Long currentUserId = getCurrentUserIdFromToken(httpRequest);

        if (currentUserId == null) {
            return ResponseEntity.status(401).build();
        }

        // Optional: Verify ownership
        Essay essay = essayRepository.findById(essayId)
                .orElseThrow(() -> new RuntimeException("Essay not found"));

        if (!essay.getUserId().equals(currentUserId)) {
            return ResponseEntity.status(403).build();
        }

        return reportRepository.findByEssayId(essayId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // NEW: Delete essay endpoint
    @DeleteMapping("/essays/{essayId}")
    public ResponseEntity<Void> deleteEssay(@PathVariable Long essayId, HttpServletRequest httpRequest) {
        Long currentUserId = getCurrentUserIdFromToken(httpRequest);

        if (currentUserId == null) {
            return ResponseEntity.status(401).build();
        }

        Essay essay = essayRepository.findById(essayId)
                .orElseThrow(() -> new RuntimeException("Essay not found"));

        // Verify ownership
        if (!essay.getUserId().equals(currentUserId)) {
            return ResponseEntity.status(403).build();
        }

        // Delete ALL reports for this essay (since there can be multiple)
        List<PlagiarismReport> reports = reportRepository.findAllByEssayId(essayId);
        if (!reports.isEmpty()) {
            reportRepository.deleteAll(reports);
        }

        // Delete essay
        essayRepository.delete(essay);

        return ResponseEntity.noContent().build();
    }


    @GetMapping("/essays")
    public ResponseEntity<List<Essay>> getAllEssays(HttpServletRequest httpRequest) {
        Long currentUserId = getCurrentUserIdFromToken(httpRequest);

        if (currentUserId == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(essayRepository.findByUserId(currentUserId));
    }



    @GetMapping("/essays/user/{userId}")
    public ResponseEntity<List<Essay>> getEssaysByStudent(@PathVariable Long userId, HttpServletRequest httpRequest) {
        Long currentUserId = getCurrentUserIdFromToken(httpRequest);
        if (currentUserId == null) {
            return ResponseEntity.status(401).build();
        }

        // Users can only see their own essays
        if (!userId.equals(currentUserId)) {
            return ResponseEntity.status(403).build();
        }

        return ResponseEntity.ok(essayRepository.findByUserId(userId));

    }
}