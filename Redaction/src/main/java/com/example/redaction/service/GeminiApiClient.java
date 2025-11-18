package com.example.redaction.service;

import com.example.redaction.DTOs.GrammarCorrectionResponse;
import com.example.redaction.DTOs.ParaphraseResponse;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Service
public class GeminiApiClient {

    @Value("${gemini.api.key}")
    private String apiKey;

    private static final String GEMINI_API_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-pro:generateContent";

    private final RestTemplate restTemplate;

    public GeminiApiClient() {
        this.restTemplate = new RestTemplate();
    }

    public GrammarCorrectionResponse correctGrammar(String text) {
        String prompt = "Corrige toutes les erreurs grammaticales, orthographiques et de ponctuation " +
                "dans le texte suivant. Retourne uniquement le texte corrigé sans explications :\n\n" + text;

        String correctedText = callGeminiApi(prompt);

        GrammarCorrectionResponse response = new GrammarCorrectionResponse();
        response.setOriginal(text);
        response.setCorrected(correctedText);
        return response;
    }

    public ParaphraseResponse paraphrase(String text) {
        String prompt = "Génère 3 reformulations différentes du texte suivant en français. " +
                "Conserve le sens original mais varie le vocabulaire et la structure. " +
                "Retourne les reformulations séparées par '|||' (trois barres verticales) :\n\n" + text;

        String paraphrasedText = callGeminiApi(prompt);

        // Séparer les reformulations
        String[] reformulations = paraphrasedText.split("\\|\\|\\|");
        List<String> reformulationsList = List.of(reformulations).stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        ParaphraseResponse response = new ParaphraseResponse();
        response.setOriginal(text);
        response.setReformulations(reformulationsList);
        return response;
    }

    private String callGeminiApi(String prompt) {
        String url = GEMINI_API_URL + "?key=" + apiKey;

        GeminiRequest request = new GeminiRequest();
        request.setContents(List.of(
                new Content(List.of(new Part(prompt)))
        ));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<GeminiRequest> entity = new HttpEntity<>(request, headers);

        try {
            ResponseEntity<GeminiResponse> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    entity,
                    GeminiResponse.class
            );

            if (response.getBody() != null &&
                    response.getBody().getCandidates() != null &&
                    !response.getBody().getCandidates().isEmpty()) {

                return response.getBody().getCandidates().get(0)
                        .getContent().getParts().get(0).getText();
            }

            throw new RuntimeException("Réponse invalide de l'API Gemini");

        } catch (Exception e) {
            throw new RuntimeException("Erreur lors de l'appel à l'API Gemini: " + e.getMessage(), e);
        }
    }




    // DTOs pour l'API Gemini
    @Data
    private static class GeminiRequest {
        private List<Content> contents;
    }

    @Data
    private static class Content {
        private List<Part> parts;

        public Content(List<Part> parts) {
            this.parts = parts;
        }
    }

    @Data
    private static class Part {
        private String text;

        public Part(String text) {
            this.text = text;
        }
    }

    @Data
    private static class GeminiResponse {
        private List<Candidate> candidates;
    }

    @Data
    private static class Candidate {
        private Content content;
    }
}