package com.example.plagiat.service;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.*;

import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class GeminiRecommendationService {

    @Value("${gemini.api.key}")
    private String geminiApiKey;

    @Value("${gemini.api.url}")
    private String geminiApiUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    @Data
    public static class RecommendationResponse {
        private List<String> recommendations;
        private List<ReformulationExample> reformulationExamples;
    }

    @Data
    public static class ReformulationExample {
        private String original;
        private String reformulated;
        private String explanation;
    }

    public RecommendationResponse generateRecommendationsWithExamples(
            double plagiarismScore,
            int matchCount,
            String language,
            String essayTitle,
            String essaySubject,
            String essayContent,
            List<MatchInfo> topMatches) {

        try {
            String prompt = buildPromptWithReformulation(
                    plagiarismScore, matchCount, language,
                    essayTitle, essaySubject, essayContent, topMatches
            );

            String url = geminiApiUrl + "?key=" + geminiApiKey;
            Map<String, Object> requestBody = buildRequestBody(prompt);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            log.info("Calling Gemini API for recommendations with reformulation examples...");

            ResponseEntity<Map> response = restTemplate.exchange(
                    url, HttpMethod.POST, entity, Map.class
            );

            if (response.getBody() == null) {
                log.warn("Empty response from Gemini API, using fallback");
                return getFallbackRecommendationsWithExamples(plagiarismScore, language);
            }

            RecommendationResponse result = parseGeminiResponseWithExamples(response.getBody(), essayContent);
            log.info("Successfully generated {} recommendations and {} reformulation examples",
                    result.getRecommendations().size(),
                    result.getReformulationExamples().size());

            return result;

        } catch (Exception e) {
            log.error("Error calling Gemini API: {}", e.getMessage(), e);
            log.info("Falling back to static recommendations");
            return getFallbackRecommendationsWithExamples(plagiarismScore, language);
        }
    }

    private Map<String, Object> buildRequestBody(String prompt) {
        Map<String, Object> requestBody = new HashMap<>();

        Map<String, Object> content = new HashMap<>();
        List<Map<String, String>> parts = new ArrayList<>();
        parts.add(Map.of("text", prompt));
        content.put("parts", parts);

        requestBody.put("contents", List.of(content));

        Map<String, Object> generationConfig = new HashMap<>();
        generationConfig.put("temperature", 0.7);
        generationConfig.put("topK", 40);
        generationConfig.put("topP", 0.95);
        generationConfig.put("maxOutputTokens", 3072);

        requestBody.put("generationConfig", generationConfig);

        return requestBody;
    }

    @SuppressWarnings("unchecked")
    private RecommendationResponse parseGeminiResponseWithExamples(
            Map<String, Object> responseBody,
            String essayContent) {
        try {
            List<Map<String, Object>> candidates = (List<Map<String, Object>>) responseBody.get("candidates");
            if (candidates == null || candidates.isEmpty()) {
                log.warn("No candidates in Gemini response");
                throw new RuntimeException("No candidates in response");
            }

            Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
            List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
            String text = (String) parts.get(0).get("text");

            log.debug("Gemini response text: {}", text.substring(0, Math.min(200, text.length())));

            RecommendationResponse response = parseStructuredResponse(text);

            // Validate that examples come from the essay
            if (essayContent != null && !essayContent.isEmpty()) {
                response.setReformulationExamples(
                        validateExamples(response.getReformulationExamples(), essayContent)
                );
            }

            // Ensure we always have some recommendations
            if (response.getRecommendations().isEmpty()) {
                log.warn("No recommendations parsed, using fallback");
                return getFallbackRecommendationsWithExamples(0.0, "fr");
            }

            return response;

        } catch (Exception e) {
            log.error("Error parsing Gemini response: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to parse recommendations: " + e.getMessage());
        }
    }

    private List<ReformulationExample> validateExamples(
            List<ReformulationExample> examples,
            String essayContent) {

        if (essayContent == null || essayContent.isEmpty()) {
            return examples;
        }

        String essayLower = essayContent.toLowerCase();

        return examples.stream()
                .filter(ex -> {
                    if (ex.getOriginal() == null || ex.getOriginal().trim().isEmpty()) {
                        return false;
                    }

                    String original = ex.getOriginal().toLowerCase();
                    String[] words = original.split("\\s+");

                    if (words.length < 3) {
                        return essayLower.contains(original);
                    }

                    // Check if first few words appear in essay
                    String firstPart = String.join(" ",
                            Arrays.copyOfRange(words, 0, Math.min(5, words.length)));

                    boolean isValid = essayLower.contains(firstPart);

                    if (!isValid) {
                        log.debug("Filtered out example not found in essay: {}",
                                ex.getOriginal().substring(0, Math.min(50, ex.getOriginal().length())));
                    }

                    return isValid;
                })
                .collect(Collectors.toList());
    }

    private RecommendationResponse parseStructuredResponse(String text) {
        RecommendationResponse response = new RecommendationResponse();
        response.setRecommendations(new ArrayList<>());
        response.setReformulationExamples(new ArrayList<>());

        // Split by reformulation section headers
        String[] sections = text.split("(?i)(?:EXEMPLES DE REFORMULATION|REFORMULATION EXAMPLES|أمثلة إعادة الصياغة)\\s*:?");

        // Parse recommendations (first section)
        if (sections.length > 0) {
            List<String> recommendations = Arrays.stream(sections[0].split("\n"))
                    .map(String::trim)
                    .filter(line -> !line.isEmpty())
                    .filter(line -> line.matches("^\\d+[.\\-):]\\s*.*"))
                    .map(line -> line.replaceFirst("^\\d+[.\\-):]\\s*", ""))
                    .filter(line -> line.length() > 10)
                    .limit(10) // Limit to max 10 recommendations
                    .collect(Collectors.toList());
            response.setRecommendations(recommendations);
        }

        // Parse reformulation examples (second section)
        if (sections.length > 1) {
            String examplesSection = sections[1];
            List<ReformulationExample> examples = parseReformulationExamples(examplesSection);
            response.setReformulationExamples(examples);
        }

        return response;
    }

    private List<ReformulationExample> parseReformulationExamples(String text) {
        List<ReformulationExample> examples = new ArrayList<>();

        // Split by example markers
        String[] exampleBlocks = text.split("(?i)(?:Exemple|Example|مثال)\\s*\\d+\\s*[:\\-]?");

        for (String block : exampleBlocks) {
            if (block.trim().isEmpty()) continue;

            ReformulationExample example = new ReformulationExample();

            try {
                // Patterns for different languages
                String originalPattern = "(?i)(?:Original|Originale|الأصلي)\\s*[:\\-]\\s*";
                String reformulatedPattern = "(?i)(?:Reformulé|Reformulated|المعاد صياغته)\\s*[:\\-]\\s*";
                String explanationPattern = "(?i)(?:Explication|Explanation|التفسير)\\s*[:\\-]\\s*";

                // Extract sections
                String[] parts = block.split(reformulatedPattern);

                if (parts.length >= 2) {
                    // Extract original
                    String originalSection = parts[0];
                    String original = extractTextAfterPattern(originalSection, originalPattern);
                    example.setOriginal(cleanText(original));

                    // Extract reformulated and explanation
                    String[] reformParts = parts[1].split(explanationPattern);
                    if (reformParts.length >= 1) {
                        example.setReformulated(cleanText(reformParts[0]));
                    }
                    if (reformParts.length >= 2) {
                        example.setExplanation(cleanText(reformParts[1]));
                    }
                }

                // Only add if we have at least original and reformulated
                if (example.getOriginal() != null && !example.getOriginal().isEmpty() &&
                        example.getReformulated() != null && !example.getReformulated().isEmpty()) {
                    examples.add(example);
                }

            } catch (Exception e) {
                log.warn("Failed to parse reformulation example: {}", e.getMessage());
            }
        }

        return examples;
    }

    private String extractTextAfterPattern(String text, String pattern) {
        String[] parts = text.split(pattern, 2);
        if (parts.length > 1) {
            return parts[1].trim();
        }
        return text.trim();
    }

    private String cleanText(String text) {
        if (text == null) return "";

        return text.trim()
                .replaceAll("\\[.*?\\]", "") // Remove brackets
                .replaceAll("\\s+", " ")      // Normalize whitespace
                .replaceAll("^[\\*\\-•]\\s*", "") // Remove leading bullets
                .replaceAll("\\n+", " ")      // Replace newlines with spaces
                .trim();
    }

    private String buildPromptWithReformulation(
            double plagiarismScore,
            int matchCount,
            String language,
            String essayTitle,
            String essaySubject,
            String essayContent,
            List<MatchInfo> topMatches) {

        String languageName = getLanguageName(language);
        String riskLevel = calculateRiskLevel(plagiarismScore);

        StringBuilder prompt = new StringBuilder();

        prompt.append("You are an expert academic writing advisor specializing in plagiarism prevention.\n\n");

        prompt.append("ESSAY INFORMATION:\n");
        prompt.append("- Title: ").append(essayTitle).append("\n");
        prompt.append("- Subject: ").append(essaySubject).append("\n");
        prompt.append("- Language: ").append(languageName).append("\n");
        prompt.append("- Plagiarism Score: ").append(String.format("%.1f%%", plagiarismScore * 100)).append("\n");
        prompt.append("- Risk Level: ").append(riskLevel).append("\n\n");

        if (!topMatches.isEmpty()) {
            prompt.append("TOP MATCHING DOCUMENTS:\n");
            topMatches.stream().limit(3).forEach(match ->
                    prompt.append("  • ").append(match.getTitle())
                            .append(" (").append(String.format("%.1f%%", match.getSimilarity() * 100))
                            .append(" similarity)\n")
            );
            prompt.append("\n");
        }

        // Include FULL essay content (or large excerpt)
        if (essayContent != null && !essayContent.isEmpty()) {
            String excerpt = essayContent.length() > 2000
                    ? essayContent.substring(0, 2000) + "..."
                    : essayContent;
            prompt.append("FULL ESSAY CONTENT:\n");
            prompt.append("```\n").append(excerpt).append("\n```\n\n");
        }

        prompt.append("CRITICAL TASK:\n");
        prompt.append("Analyze the ACTUAL essay content above and provide your response in ").append(languageName).append(" with TWO SECTIONS:\n\n");

        prompt.append("SECTION 1: GENERAL RECOMMENDATIONS\n");
        prompt.append("Provide EXACTLY 6 actionable recommendations to reduce plagiarism:\n");
        prompt.append("1. [First recommendation]\n");
        prompt.append("2. [Second recommendation]\n");
        prompt.append("... (continue to 6)\n\n");

        prompt.append("SECTION 2: ").append(getReformulationHeader(language)).append("\n");
        prompt.append("⚠️ MANDATORY: Extract 2-3 ACTUAL sentences or phrases FROM THE ESSAY CONTENT ABOVE.\n");
        prompt.append("DO NOT create generic examples. You MUST use text that appears in the essay.\n\n");

        if (plagiarismScore > 0.7) {
            prompt.append("Since plagiarism score is HIGH (").append(String.format("%.1f%%", plagiarismScore * 100))
                    .append("), focus on the most problematic passages that likely contributed to the high similarity.\n\n");
        }

        prompt.append("For each example, use this EXACT format:\n\n");

        if (language.toLowerCase().startsWith("fr")) {
            prompt.append("Exemple 1:\n");
            prompt.append("Original: [phrase EXACTE extraite du texte de l'essai ci-dessus - copiez le texte tel quel]\n");
            prompt.append("Reformulé: [version améliorée en paraphrasant avec des synonymes et une structure différente]\n");
            prompt.append("Explication: [pourquoi cette reformulation réduit le plagiat - mentionnez les techniques utilisées]\n\n");
        } else if (language.toLowerCase().startsWith("ar")) {
            prompt.append("مثال 1:\n");
            prompt.append("الأصلي: [عبارة دقيقة مستخرجة من نص المقال أعلاه - انسخ النص كما هو]\n");
            prompt.append("المعاد صياغته: [نسخة محسنة بإعادة الصياغة مع مرادفات وبنية مختلفة]\n");
            prompt.append("التفسير: [لماذا هذه الصياغة تقلل الانتحال - اذكر التقنيات المستخدمة]\n\n");
        } else {
            prompt.append("Example 1:\n");
            prompt.append("Original: [EXACT phrase extracted from the essay text above - copy the text as is]\n");
            prompt.append("Reformulated: [improved version by paraphrasing with synonyms and different structure]\n");
            prompt.append("Explanation: [why this reformulation reduces plagiarism - mention techniques used]\n\n");
        }

        prompt.append("STRICT REQUIREMENTS:\n");
        prompt.append("✓ Write EVERYTHING in ").append(languageName).append("\n");
        prompt.append("✓ Use the EXACT format shown above\n");
        prompt.append("✓ Extract REAL sentences from the essay - DO NOT invent generic examples\n");
        prompt.append("✓ Copy the original text EXACTLY as it appears in the essay\n");
        prompt.append("✓ If the essay is short, use whatever text is available\n");
        prompt.append("✓ Show specific improvements: synonyms, sentence restructuring, voice changes\n");
        prompt.append("✓ In explanations, mention specific techniques: synonyms used, passive→active voice, sentence splitting, etc.\n");
        prompt.append("✓ Make examples practical and directly applicable\n\n");

        prompt.append("Remember: The student needs to see how to improve THEIR OWN writing, not generic examples.\n");

        return prompt.toString();
    }

    private String getReformulationHeader(String language) {
        if (language.toLowerCase().startsWith("fr")) return "EXEMPLES DE REFORMULATION";
        if (language.toLowerCase().startsWith("ar")) return "أمثلة إعادة الصياغة";
        if (language.toLowerCase().startsWith("es")) return "EJEMPLOS DE REFORMULACIÓN";
        if (language.toLowerCase().startsWith("de")) return "UMFORMULIERUNGSBEISPIELE";
        return "REFORMULATION EXAMPLES";
    }

    private RecommendationResponse getFallbackRecommendationsWithExamples(double plagiarismScore, String language) {
        RecommendationResponse response = new RecommendationResponse();
        response.setRecommendations(getFallbackRecommendations(plagiarismScore, language));
        response.setReformulationExamples(getFallbackExamples(language));
        return response;
    }

    private List<ReformulationExample> getFallbackExamples(String language) {
        List<ReformulationExample> examples = new ArrayList<>();

        if (language.toLowerCase().startsWith("fr")) {
            ReformulationExample ex1 = new ReformulationExample();
            ex1.setOriginal("Les résultats montrent que la température augmente.");
            ex1.setReformulated("L'analyse des données révèle une élévation progressive de la température.");
            ex1.setExplanation("Utilisation de synonymes et restructuration de la phrase");
            examples.add(ex1);

            ReformulationExample ex2 = new ReformulationExample();
            ex2.setOriginal("Cette méthode est très efficace pour résoudre le problème.");
            ex2.setReformulated("L'approche proposée démontre une efficacité notable dans la résolution de cette problématique.");
            ex2.setExplanation("Vocabulaire plus académique et formulation plus précise");
            examples.add(ex2);
        } else if (language.toLowerCase().startsWith("ar")) {
            ReformulationExample ex1 = new ReformulationExample();
            ex1.setOriginal("النتائج تظهر أن درجة الحرارة ترتفع.");
            ex1.setReformulated("يكشف تحليل البيانات عن ارتفاع تدريجي في درجة الحرارة.");
            ex1.setExplanation("استخدام المرادفات وإعادة هيكلة الجملة");
            examples.add(ex1);

            ReformulationExample ex2 = new ReformulationExample();
            ex2.setOriginal("هذه الطريقة فعالة جداً لحل المشكلة.");
            ex2.setReformulated("يُظهر النهج المقترح فعالية ملحوظة في معالجة هذه القضية.");
            ex2.setExplanation("مفردات أكثر أكاديمية وصياغة أكثر دقة");
            examples.add(ex2);
        } else {
            ReformulationExample ex1 = new ReformulationExample();
            ex1.setOriginal("The results show that temperature increases.");
            ex1.setReformulated("Data analysis reveals a progressive elevation in temperature.");
            ex1.setExplanation("Using synonyms and restructuring the sentence");
            examples.add(ex1);

            ReformulationExample ex2 = new ReformulationExample();
            ex2.setOriginal("This method is very effective for solving the problem.");
            ex2.setReformulated("The proposed approach demonstrates notable efficacy in addressing this issue.");
            ex2.setExplanation("More academic vocabulary and precise formulation");
            examples.add(ex2);
        }

        return examples;
    }

    private List<String> getFallbackRecommendations(double plagiarismScore, String language) {
        if (language.toLowerCase().startsWith("fr")) {
            if (plagiarismScore >= 0.85) {
                return List.of(
                        "Réécriture complète requise : Reformulez entièrement votre travail avec vos propres mots.",
                        "Utilisez vos propres structures de phrases et votre vocabulaire personnel.",
                        "Ajoutez des citations appropriées avec guillemets pour tout texte repris.",
                        "Développez votre analyse personnelle et votre interprétation critique.",
                        "Consultez un tuteur pour améliorer vos compétences de paraphrase.",
                        "Créez un plan original avant de rédiger pour structurer vos idées."
                );
            } else if (plagiarismScore >= 0.50) {
                return List.of(
                        "Améliorez la paraphrase des sections identifiées comme similaires.",
                        "Renforcez vos transitions entre les idées pour créer un flux unique.",
                        "Ajoutez plus d'exemples personnels et d'analyses originales.",
                        "Vérifiez que toutes les sources sont correctement citées.",
                        "Restructurez certains paragraphes pour créer une organisation unique.",
                        "Développez davantage vos arguments avec votre propre raisonnement."
                );
            }
            return List.of(
                    "Excellent travail ! Continuez à développer vos idées personnelles.",
                    "Maintenez vos bonnes pratiques de citation et de référencement.",
                    "Votre style d'écriture est distinct, continuez ainsi.",
                    "Assurez-vous de toujours citer vos sources même pour les idées générales.",
                    "Partagez vos techniques avec d'autres étudiants.",
                    "Continuez à enrichir votre argumentation avec des exemples originaux."
            );
        } else if (language.toLowerCase().startsWith("ar")) {
            if (plagiarismScore >= 0.85) {
                return List.of(
                        "مطلوب إعادة كتابة كاملة: أعد صياغة عملك بالكامل بكلماتك الخاصة.",
                        "استخدم بنية جملك الخاصة ومفرداتك الشخصية.",
                        "أضف اقتباسات مناسبة مع علامات اقتباس لأي نص مأخوذ.",
                        "طور تحليلك الشخصي وتفسيرك النقدي.",
                        "استشر مدرساً لتحسين مهاراتك في إعادة الصياغة.",
                        "أنشئ مخططاً أصلياً قبل الكتابة لتنظيم أفكارك."
                );
            } else if (plagiarismScore >= 0.50) {
                return List.of(
                        "حسّن إعادة صياغة الأقسام المحددة كمشابهة.",
                        "عزز انتقالاتك بين الأفكار لخلق تدفق فريد.",
                        "أضف المزيد من الأمثلة الشخصية والتحليلات الأصلية.",
                        "تحقق من أن جميع المصادر مقتبسة بشكل صحيح.",
                        "أعد هيكلة بعض الفقرات لإنشاء تنظيم فريد.",
                        "طور حججك أكثر بتفكيرك الخاص."
                );
            }
            return List.of(
                    "عمل ممتاز! استمر في تطوير أفكارك الشخصية.",
                    "حافظ على ممارساتك الجيدة في الاقتباس والإسناد.",
                    "أسلوب كتابتك مميز، استمر على هذا النحو.",
                    "تأكد دائماً من الاستشهاد بمصادرك حتى للأفكار العامة.",
                    "شارك تقنياتك مع طلاب آخرين.",
                    "استمر في إثراء حججك بأمثلة أصلية."
            );
        }

        // English fallback
        if (plagiarismScore >= 0.85) {
            return List.of(
                    "Complete rewrite required: Rephrase your entire work in your own words.",
                    "Use your own sentence structures and personal vocabulary.",
                    "Add proper citations with quotation marks for any borrowed text.",
                    "Develop your personal analysis and critical interpretation.",
                    "Consult a tutor to improve your paraphrasing skills.",
                    "Create an original outline before writing to structure your ideas."
            );
        } else if (plagiarismScore >= 0.50) {
            return List.of(
                    "Improve paraphrasing of sections identified as similar.",
                    "Strengthen your transitions between ideas to create unique flow.",
                    "Add more personal examples and original analyses.",
                    "Verify that all sources are properly cited.",
                    "Restructure some paragraphs to create unique organization.",
                    "Develop your arguments further with your own reasoning."
            );
        }

        return List.of(
                "Excellent work! Continue developing your personal ideas.",
                "Maintain your good citation and referencing practices.",
                "Your writing style is distinct, keep it up.",
                "Always cite your sources even for general ideas.",
                "Share your techniques with other students.",
                "Continue enriching your arguments with original examples."
        );
    }

    private String calculateRiskLevel(double score) {
        if (score >= 0.95) return "CRITICAL";
        if (score >= 0.85) return "HIGH";
        if (score >= 0.70) return "MODERATE";
        if (score >= 0.50) return "LOW";
        return "NONE";
    }

    private String getLanguageName(String code) {
        if (code == null) return "French";
        String langCode = code.toLowerCase().substring(0, Math.min(2, code.length()));
        switch (langCode) {
            case "fr": return "French";
            case "en": return "English";
            case "ar": return "Arabic";
            case "es": return "Spanish";
            case "de": return "German";
            default: return "French";
        }
    }

    public static class MatchInfo {
        private final String title;
        private final double similarity;

        public MatchInfo(String title, double similarity) {
            this.title = title;
            this.similarity = similarity;
        }

        public String getTitle() {
            return title;
        }

        public double getSimilarity() {
            return similarity;
        }
    }
}