package com.example.redaction.service;

import com.example.redaction.DTOs.*;
import com.example.redaction.entity.*;
import com.example.redaction.repository.CorrectionReportRepository;
import com.example.redaction.repository.DocumentRepository;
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
public class RedactionService {

    private final DocumentRepository documentRepository;
    private final CorrectionReportRepository reportRepository;
    private final GeminiApiClient geminiClient; // Remplacé PythonModelClient par GeminiApiClient
    private final PdfExtractionService pdfService;

    @Transactional
    public Document submitDocument(String text, String title, String username, Long userId) {
        Document document = new Document();
        document.setUserId(userId);
        document.setUsername(username);
        document.setTitle(title);
        document.setOriginalContent(text);
        document.setCreatedAt(LocalDateTime.now());
        document.setIsCorrected(false);

        return documentRepository.save(document);
    }

    @Transactional
    public Document uploadDocument(Long userId, String username, MultipartFile file) throws IOException {
        String content = pdfService.extractTextFromPdf(file);

        Document document = new Document();
        document.setUserId(userId);
        document.setUsername(username);
        document.setTitle(file.getOriginalFilename().replace(".pdf", ""));
        document.setOriginalContent(content);
        document.setFileName(file.getOriginalFilename());
        document.setCreatedAt(LocalDateTime.now());
        document.setIsCorrected(false);

        return documentRepository.save(document);
    }

    @Transactional
    public CorrectionResponse correctDocument(Long documentId) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        // Delete existing report if any
        reportRepository.findByDocumentId(documentId).ifPresent(existingReport -> {
            reportRepository.delete(existingReport);
            reportRepository.flush();
        });

        // Utiliser Gemini pour la correction grammaticale
        GrammarCorrectionResponse grammarResponse =
                geminiClient.correctGrammar(document.getOriginalContent());

        // Create report
        CorrectionReport report = new CorrectionReport();
        report.setDocument(document);
        report.setDocumentId(documentId);
        report.setOriginalText(document.getOriginalContent());
        report.setCorrectedText(grammarResponse.getCorrected());
        report.setCorrectedAt(LocalDateTime.now());
        report.setStatus("Correction completed");

        // Generate mock suggestions
        List<Suggestion> suggestions = generateMockSuggestions(report);
        report.setSuggestions(suggestions);
        report.setTotalSuggestions(suggestions.size());

        // Save
        reportRepository.save(report);

        // Update document
        document.setCorrectedContent(grammarResponse.getCorrected());
        document.setLastCorrectedAt(LocalDateTime.now());
        document.setIsCorrected(true);
        documentRepository.save(document);

        return buildCorrectionResponse(report);
    }

    public List<Document> getUserDocuments(Long userId) {
        return documentRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Optional<CorrectionReport> getDocumentReport(Long documentId) {
        return reportRepository.findByDocumentId(documentId);
    }

    // Helper methods
    private List<Suggestion> generateMockSuggestions(CorrectionReport report) {
        List<Suggestion> suggestions = new ArrayList<>();

        Suggestion s1 = new Suggestion();
        s1.setReport(report);
        s1.setType(SuggestionType.GRAMMAR);
        s1.setOriginal("je suis aller");
        s1.setCorrection("je suis allé");
        s1.setRule("Accord du participe passé");
        s1.setStartPosition(0);
        s1.setEndPosition(14);
        suggestions.add(s1);

        Suggestion s2 = new Suggestion();
        s2.setReport(report);
        s2.setType(SuggestionType.STYLE);
        s2.setOriginal("très très");
        s2.setCorrection("extrêmement");
        s2.setRule("Éviter les répétitions");
        s2.setStartPosition(20);
        s2.setEndPosition(29);
        suggestions.add(s2);

        return suggestions;
    }

    private CorrectionResponse buildCorrectionResponse(CorrectionReport report) {
        CorrectionResponse response = new CorrectionResponse();
        response.setDocumentId(report.getDocumentId());
        response.setOriginalText(report.getOriginalText());
        response.setCorrectedText(report.getCorrectedText());
        response.setTotalSuggestions(report.getTotalSuggestions());
        response.setStatus(report.getStatus());

        List<SuggestionDTO> suggestionDTOs = report.getSuggestions().stream()
                .map(this::toSuggestionDTO)
                .toList();
        response.setSuggestions(suggestionDTOs);

        return response;
    }

    private SuggestionDTO toSuggestionDTO(Suggestion suggestion) {
        SuggestionDTO dto = new SuggestionDTO();
        dto.setType(suggestion.getType());
        dto.setOriginal(suggestion.getOriginal());
        dto.setCorrection(suggestion.getCorrection());
        dto.setRule(suggestion.getRule());
        dto.setStartPosition(suggestion.getStartPosition());
        dto.setEndPosition(suggestion.getEndPosition());
        return dto;
    }
}