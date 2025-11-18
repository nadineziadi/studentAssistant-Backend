package com.example.redaction.controller;

import com.example.redaction.DTOs.CorrectionResponse;
import com.example.redaction.DTOs.GrammarCorrectionResponse;
import com.example.redaction.DTOs.ParaphraseResponse;
import com.example.redaction.DTOs.TranslationResponse;
import com.example.redaction.entity.CorrectionReport;
import com.example.redaction.entity.Document;
import com.example.redaction.config.JwtUtil;
import com.example.redaction.service.GeminiApiClient;
import com.example.redaction.service.PythonModelClient;
import com.example.redaction.service.RedactionService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/redaction")
@RequiredArgsConstructor
public class RedactionController {

    private final RedactionService redactionService;
    private final GeminiApiClient geminiClient; // Ajouté
    private final PythonModelClient pythonClient; // Gardé pour la traduction
    private final JwtUtil jwtUtil;

    // Helper methods for JWT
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

    // Submit text document
    @PostMapping("/documents/submit")
    public ResponseEntity<Document> submitDocument(
            @RequestBody Map<String, String> payload,
            HttpServletRequest httpRequest) {

        String username = getCurrentUsernameFromToken(httpRequest);
        Long userId = getCurrentUserIdFromToken(httpRequest);

        if (userId == null || username == null) {
            return ResponseEntity.status(401).build();
        }

        String text = payload.get("text");
        String title = payload.getOrDefault("title", "Document sans titre");

        Document document = redactionService.submitDocument(text, title, username, userId);
        return ResponseEntity.ok(document);
    }

    // Upload file document
    @PostMapping("/documents/upload")
    public ResponseEntity<Document> uploadDocument(
            @RequestParam("file") MultipartFile file,
            HttpServletRequest httpRequest) throws IOException {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        String username = getCurrentUsernameFromToken(httpRequest);

        if (userId == null || username == null) {
            return ResponseEntity.status(401).build();
        }

        Document document = redactionService.uploadDocument(userId, username, file);
        return ResponseEntity.ok(document);
    }

    // Correct document
    @PostMapping("/documents/{documentId}/correct")
    public ResponseEntity<CorrectionResponse> correctDocument(
            @PathVariable Long documentId,
            HttpServletRequest httpRequest) {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        CorrectionResponse response = redactionService.correctDocument(documentId);
        return ResponseEntity.ok(response);
    }

    // Get user documents
    @GetMapping("/documents")
    public ResponseEntity<List<Document>> getUserDocuments(HttpServletRequest httpRequest) {
        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        return ResponseEntity.ok(redactionService.getUserDocuments(userId));
    }

    // Get document report
    @GetMapping("/documents/{documentId}/report")
    public ResponseEntity<CorrectionReport> getDocumentReport(
            @PathVariable Long documentId,
            HttpServletRequest httpRequest) {

        Long userId = getCurrentUserIdFromToken(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }

        return redactionService.getDocumentReport(documentId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Direct grammar correction (without saving) - Utilise Gemini
    @PostMapping("/grammar")
    public ResponseEntity<GrammarCorrectionResponse> correctGrammar(
            @RequestBody Map<String, String> payload) {

        String text = payload.get("text");
        GrammarCorrectionResponse response = geminiClient.correctGrammar(text);
        return ResponseEntity.ok(response);
    }

    // Translation endpoints - Garde Python pour la traduction
    @PostMapping("/translate/en-fr")
    public ResponseEntity<TranslationResponse> translateEnToFr(
            @RequestBody Map<String, String> payload) {

        String text = payload.get("text");
        TranslationResponse response = pythonClient.translateEnToFr(text);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/translate/fr-en")
    public ResponseEntity<TranslationResponse> translateFrToEn(
            @RequestBody Map<String, String> payload) {

        String text = payload.get("text");
        TranslationResponse response = pythonClient.translateFrToEn(text);
        return ResponseEntity.ok(response);
    }

    // Paraphrase endpoint - Utilise Gemini
    @PostMapping("/paraphrase")
    public ResponseEntity<ParaphraseResponse> paraphrase(
            @RequestBody Map<String, String> payload) {

        String text = payload.get("text");
        ParaphraseResponse response = geminiClient.paraphrase(text);
        return ResponseEntity.ok(response);
    }


    @PostMapping("/style-adaptation")
    public ResponseEntity<Map<String, Object>> styleAdaptation(
            @RequestBody Map<String, String> payload) {

        String text = payload.get("text");
        String style = payload.get("style");

        if (text == null || text.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Le texte est vide"));
        }
        if (style == null || style.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Le style est manquant"));
        }

        try {
            // 1️⃣ Correction grammaticale
            GrammarCorrectionResponse correctedResponse = geminiClient.correctGrammar(text);
            String correctedText = correctedResponse.getCorrected();

            // 2️⃣ Paraphrase
            ParaphraseResponse paraphraseResponse = geminiClient.paraphrase(correctedText);
            String paraphrasedText = paraphraseResponse.getReformulations().isEmpty() ?
                    correctedText : paraphraseResponse.getReformulations().get(0);

            // 3️⃣ Adaptation de style - CORRECTION ICI
            String stylePrompt = String.format(
                    "Tu es un assistant de rédaction expert. Réécris EXCLUSIVEMENT le texte suivant dans un style %s.\n\n"
                            + "Règles strictes pour le style %s :\n"
                            + "%s\n\n"
                            + "Texte à réécrire : \"%s\"\n\n"
                            + "IMPORTANT : Retourne UNIQUEMENT le texte réécrit final, sans commentaires, sans explications, sans salutations, sans le prompt, sans répéter le texte original.",
                    style.toLowerCase(),
                    style.toLowerCase(),
                    getStyleInstructions(style),
                    paraphrasedText
            );

            // Appeler Gemini avec le prompt corrigé
            GrammarCorrectionResponse styleResponse = geminiClient.correctGrammar(stylePrompt);
            String adaptedText = extractAdaptedText(styleResponse.getCorrected(), paraphrasedText);

            Map<String, Object> response = Map.of(
                    "original", text,
                    "corrected_text", correctedText,
                    "paraphrased_text", paraphrasedText,
                    "style", style,
                    "adapted_text", adaptedText
            );

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Erreur lors de l'adaptation de style: " + e.getMessage()));
        }
    }

    // Méthode pour obtenir les instructions de style
    private String getStyleInstructions(String style) {
        switch (style.toLowerCase()) {
            case "académique":
                return "- Langage formel et soutenu\n- Vocabulaire technique et précis\n- Phrases complexes et structurées\n- Ton objectif et impersonnel\n- Éviter le langage familier";
            case "créatif":
                return "- Langage imagé et évocateur\n- Métaphores et comparaisons originales\n- Rythme varié dans les phrases\n- Expression personnelle et unique\n- Éviter la répétition";
            case "journalistique":
                return "- Phrases courtes et percutantes\n- Vocabulaire accessible au grand public\n- Structure claire (qui, quoi, quand, où, pourquoi)\n- Ton neutre, factuel et informatif\n- Accroche engageante";
            case "professionnel":
                return "- Langage poli et respectueux\n- Structure logique et organisée\n- Vocabulaire business adapté\n- Ton confident et compétent\n- Formulations diplomatiques";
            case "email":
                return "- Formule de politesse adaptée au contexte\n- Sujet clair et concis\n- Message direct et professionnel\n- Structure : objet, salutation, corps, formule de politesse, signature\n- Ton courtois mais efficient";
            default:
                return "- Langage clair et adapté au contexte\n- Structure cohérente\n- Ton approprié à la situation";
        }
    }

    // Méthode pour extraire et nettoyer le texte adapté
    private String extractAdaptedText(String apiResponse, String originalText) {
        if (apiResponse == null || apiResponse.isEmpty()) {
            return "Erreur : réponse vide de l'API";
        }

        String cleanedText = apiResponse;

        // Supprimer les parties du prompt qui pourraient être répétées
        String[] patternsToRemove = {
                "Tu es un assistant de rédaction expert.",
                "Réécris EXCLUSIVEMENT le texte suivant",
                "Règles strictes pour le style",
                "Texte à réécrire :",
                "IMPORTANT :.*sans répéter le texte original",
                "Conserve le sens du texte",
                "Instructions selon le style choisi"
        };

        for (String pattern : patternsToRemove) {
            cleanedText = cleanedText.replace(pattern, "");
        }

        // Supprimer les guillemets autour du texte original s'ils sont présents
        cleanedText = cleanedText.replace("\"" + originalText + "\"", "");

        // Nettoyer les espaces et lignes vides
        cleanedText = cleanedText
                .replaceAll("(?m)^\\s*$[\n\r]{1,}", "") // Lignes vides
                .replaceAll("\\n\\s*\\n", "\n") // Lignes vides multiples
                .trim();

        // Si le texte nettoyé est vide, retourner la réponse originale
        return cleanedText.isEmpty() ? apiResponse : cleanedText;
    }
}