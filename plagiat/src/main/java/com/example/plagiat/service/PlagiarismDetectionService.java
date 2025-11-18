package com.example.plagiat.service;

import com.example.plagiat.dto.*;
import com.example.plagiat.entity.Essay;
import com.example.plagiat.entity.PlagiarismMatch;
import com.example.plagiat.entity.PlagiarismReport;
import com.example.plagiat.repository.EssayRepository;
import com.example.plagiat.repository.PlagiarismReportRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PlagiarismDetectionService {
    private final EssayRepository essayRepository;
    private final PlagiarismReportRepository reportRepository;
    private final PythonModelClient pythonClient;
    private final GeminiRecommendationService geminiRecommendationService;

    @Transactional
    public Essay submitEssay(EssaySubmissionRequest request, String username, Long userId) {
        // Detect language from content
        LanguageDetectionResponse detectedLang = pythonClient.detectLanguage(request.getContent());

        // Validate language match
        if (!isLanguageMatch(request.getLanguage(), detectedLang.getDetectedLanguage())) {
            throw new com.example.plagiat.exception.LanguageMismatchException(
                    "Le contenu ne correspond pas à la langue sélectionnée. " +
                            "Langue détectée: " + getLanguageName(detectedLang.getDetectedLanguage()) +
                            ", Langue sélectionnée: " + getLanguageName(request.getLanguage()));
        }

        Essay essay = new Essay();
        essay.setUserId(userId);
        essay.setUsername(username);
        essay.setSubject(request.getSubject());
        essay.setTitle(request.getTitle());
        essay.setLanguage(request.getLanguage());
        essay.setContent(request.getContent());
        essay.setSubmittedAt(LocalDateTime.now());
        essay.setIsPlagiarismChecked(false);

        // Get embedding from Python service
        EmbeddingResponse embeddingResp = pythonClient.getEmbedding(request.getContent());
        essay.setEmbedding(convertEmbeddingToJson(embeddingResp.getEmbedding()));

        return essayRepository.save(essay);
    }

    @Transactional
    public PlagiarismCheckResponse checkPlagiarism(Long essayId) {
        Essay essay = essayRepository.findById(essayId)
                .orElseThrow(() -> new RuntimeException("Essay not found"));

        // Get ALL other essays
        List<Essay> allEssays = essayRepository.findAll();
        List<Essay> otherEssays = allEssays.stream()
                .filter(e -> !e.getId().equals(essayId))
                .collect(Collectors.toList());

        if (otherEssays.isEmpty()) {
            return createNoPlagiarismResponseWithAI(essayId, essay);
        }

        // Get embeddings
        List<Double> queryEmbedding = parseEmbedding(essay.getEmbedding());
        List<List<Double>> dbEmbeddings = otherEssays.stream()
                .map(e -> parseEmbedding(e.getEmbedding()))
                .collect(Collectors.toList());

        // Calculate similarities in batch
        BatchSimilarityResponse similarities = pythonClient.calculateBatchSimilarity(
                queryEmbedding, dbEmbeddings
        );

        // Create matches
        List<PlagiarismMatch> matches = new ArrayList<>();
        double maxSimilarity = 0.0;

        for (int i = 0; i < similarities.getSimilarities().size(); i++) {
            double similarity = similarities.getSimilarities().get(i);
            if (similarity > 0.7) {
                Essay matchedEssay = otherEssays.get(i);
                PlagiarismMatch match = new PlagiarismMatch();
                match.setMatchedEssayId(matchedEssay.getId());
                match.setSimilarityScore(similarity);
                match.setMatchedStudentId(matchedEssay.getUsername());
                matches.add(match);
                maxSimilarity = Math.max(maxSimilarity, similarity);
            }
        }

        // Save report
        PlagiarismReport report = new PlagiarismReport();
        report.setEssayId(essayId);
        report.setOverallPlagiarismScore(maxSimilarity);
        report.setCheckedAt(LocalDateTime.now());
        report.setMatches(matches);

        matches.forEach(m -> m.setReport(report));
        reportRepository.save(report);

        essay.setIsPlagiarismChecked(true);
        essayRepository.save(essay);

        return buildResponseWithAI(report, essay, otherEssays);
    }

    private PlagiarismCheckResponse buildResponseWithAI(
            PlagiarismReport report,
            Essay essay,
            List<Essay> essays) {

        PlagiarismCheckResponse response = new PlagiarismCheckResponse();
        response.setEssayId(report.getEssayId());
        response.setOverallPlagiarismScore(report.getOverallPlagiarismScore());
        response.setRiskLevel(calculateRiskLevel(report.getOverallPlagiarismScore()));

        Map<Long, Essay> essayMap = essays.stream()
                .collect(Collectors.toMap(Essay::getId, e -> e));

        List<MatchDetail> matchDetails = report.getMatches().stream()
                .map(m -> {
                    MatchDetail detail = new MatchDetail();
                    detail.setMatchedEssayId(m.getMatchedEssayId());
                    detail.setMatchedStudentId(m.getMatchedStudentId());
                    detail.setSimilarityScore(m.getSimilarityScore());
                    Essay matched = essayMap.get(m.getMatchedEssayId());
                    if (matched != null) {
                        detail.setTitle(matched.getTitle());
                        detail.setSubject(matched.getSubject());
                        detail.setLanguage(matched.getLanguage());
                    }
                    return detail;
                })
                .collect(Collectors.toList());

        response.setMatches(matchDetails);
        response.setMatchesFound(matchDetails.size());
        response.setTotalEssaysCompared(essays.size());

        // Generate AI recommendations WITH reformulation examples
        List<GeminiRecommendationService.MatchInfo> topMatches = matchDetails.stream()
                .sorted((a, b) -> Double.compare(b.getSimilarityScore(), a.getSimilarityScore()))
                .limit(3)
                .map(m -> new GeminiRecommendationService.MatchInfo(
                        m.getTitle() != null ? m.getTitle() : "Untitled",
                        m.getSimilarityScore()
                ))
                .collect(Collectors.toList());

        // CHANGED: Use the new method that returns RecommendationResponse with examples
        GeminiRecommendationService.RecommendationResponse aiResponse =
                geminiRecommendationService.generateRecommendationsWithExamples(
                        report.getOverallPlagiarismScore(),
                        report.getMatches().size(),
                        essay.getLanguage(),
                        essay.getTitle(),
                        essay.getSubject(),
                        essay.getContent(), // Pass full content for better reformulation examples
                        topMatches
                );

        // Set recommendations
        response.setRecommendations(aiResponse.getRecommendations());

        // NEW: Set reformulation examples
        List<PlagiarismCheckResponse.ReformulationExample> examples =
                aiResponse.getReformulationExamples().stream()
                        .map(ex -> {
                            PlagiarismCheckResponse.ReformulationExample dto =
                                    new PlagiarismCheckResponse.ReformulationExample();
                            dto.setOriginal(ex.getOriginal());
                            dto.setReformulated(ex.getReformulated());
                            dto.setExplanation(ex.getExplanation());
                            return dto;
                        })
                        .collect(Collectors.toList());
        response.setReformulationExamples(examples);

        response.setStatus("Plagiarism check completed");
        return response;
    }

    private PlagiarismCheckResponse createNoPlagiarismResponseWithAI(Long essayId, Essay essay) {
        PlagiarismCheckResponse response = new PlagiarismCheckResponse();
        response.setEssayId(essayId);
        response.setRiskLevel("NONE");
        response.setOverallPlagiarismScore(0.0);
        response.setMatches(new ArrayList<>());
        response.setMatchesFound(0);
        response.setTotalEssaysCompared(0);
        response.setStatus("No other submissions to compare");

        // Generate AI recommendations with examples for clean essay
        GeminiRecommendationService.RecommendationResponse aiResponse =
                geminiRecommendationService.generateRecommendationsWithExamples(
                        0.0,
                        0,
                        essay.getLanguage(),
                        essay.getTitle(),
                        essay.getSubject(),
                        essay.getContent(), // Pass full content for better examples
                        new ArrayList<>()
                );

        response.setRecommendations(aiResponse.getRecommendations());

        // Add reformulation examples
        List<PlagiarismCheckResponse.ReformulationExample> examples =
                aiResponse.getReformulationExamples().stream()
                        .map(ex -> {
                            PlagiarismCheckResponse.ReformulationExample dto =
                                    new PlagiarismCheckResponse.ReformulationExample();
                            dto.setOriginal(ex.getOriginal());
                            dto.setReformulated(ex.getReformulated());
                            dto.setExplanation(ex.getExplanation());
                            return dto;
                        })
                        .collect(Collectors.toList());
        response.setReformulationExamples(examples);

        return response;
    }

    // Helper methods
    private boolean isLanguageMatch(String selectedLang, String detectedLang) {
        String selected = selectedLang.toLowerCase().substring(0, 2);
        String detected = detectedLang.toLowerCase();

        if (detected.startsWith("fr")) return selected.equals("fr");
        if (detected.startsWith("en")) return selected.equals("en");
        if (detected.startsWith("ar")) return selected.equals("ar");
        if (detected.startsWith("es")) return selected.equals("es");
        if (detected.startsWith("de")) return selected.equals("de");

        return selected.equals(detected.substring(0, 2));
    }

    private String getLanguageName(String code) {
        String langCode = code.toLowerCase().substring(0, 2);
        switch (langCode) {
            case "fr": return "Français";
            case "en": return "Anglais";
            case "ar": return "Arabe";
            case "es": return "Espagnol";
            case "de": return "Allemand";
            default: return code;
        }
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

    private String calculateRiskLevel(double score) {
        if (score >= 0.95) return "CRITICAL";
        if (score >= 0.85) return "HIGH";
        if (score >= 0.70) return "MODERATE";
        if (score >= 0.50) return "LOW";
        return "NONE";
    }
}