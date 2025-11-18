package com.example.resume.client;

import com.example.resume.dto.SummaryResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.io.IOException;

@Component
public class SummarizerClient {

    private final WebClient webClient;

    public SummarizerClient() {
        this.webClient = WebClient.builder()
                .baseUrl("http://localhost:5000")
                .build();
    }

    // Summarize plain text
    public String summarizeText(String text) {
        SummaryResponse response = webClient.post()
                .uri("/summarize")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"text\": \"" + text.replace("\"", "\\\"") + "\"}")
                .retrieve()
                .bodyToMono(SummaryResponse.class)
                .block();

        return response != null && response.isSuccess()
                ? response.getSummary()
                : "Pas de résumé généré (erreur: " + (response != null ? response.getError() : "null") + ")";
    }

    // Summarize uploaded file
    public String summarizeFile(MultipartFile file) throws IOException {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();

        ByteArrayResource fileResource = new ByteArrayResource(file.getBytes()) {
            @Override
            public String getFilename() {
                return file.getOriginalFilename();
            }
        };

        body.add("file", fileResource);

        SummaryResponse response = webClient.post()
                .uri("/summarize-file")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(body))
                .retrieve()
                .bodyToMono(SummaryResponse.class)
                .block();

        return response != null && response.isSuccess()
                ? response.getSummary()
                : "Pas de résumé généré (erreur: " + (response != null ? response.getError() : "null") + ")";
    }
}
