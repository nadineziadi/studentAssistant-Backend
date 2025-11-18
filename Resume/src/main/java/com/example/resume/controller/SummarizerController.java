package com.example.resume.controller;

import com.example.resume.client.SummarizerClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/summarizer")
@CrossOrigin(origins = "http://localhost:4200")
public class SummarizerController {

    @Autowired
    private SummarizerClient summarizerClient;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // -----------------------
    // Summarize plain text0
    // -----------------------
    @PostMapping("/text")
    public ResponseEntity<?> summarizeText(@RequestBody Map<String, String> payload) {
        try {
            String text = payload.get("text");
            String result = summarizerClient.summarizeText(text);

            // Try parsing as JSON, fallback if not JSON
            JsonNode responseJson;
            try {
                responseJson = objectMapper.readTree(result);
            } catch (Exception e) {
                ObjectNode fallback = objectMapper.createObjectNode();
                fallback.put("summary", result);
                responseJson = fallback;
            }

            String summary = responseJson.has("summary") ? responseJson.get("summary").asText() : "Pas de résumé généré";
            return ResponseEntity.ok(objectMapper.createObjectNode().put("summary", summary));

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(objectMapper.createObjectNode().put("error", e.getMessage()));
        }
    }

    // -----------------------
    // Summarize uploaded file
    // -----------------------
    @PostMapping("/file")
    public ResponseEntity<?> summarizeFile(@RequestParam("file") MultipartFile file) {
        try {
            String result = summarizerClient.summarizeFile(file);

            // Try parsing as JSON, fallback if not JSON
            JsonNode responseJson;
            try {
                responseJson = objectMapper.readTree(result);
            } catch (Exception e) {
                ObjectNode fallback = objectMapper.createObjectNode();
                fallback.put("summary", result);
                responseJson = fallback;
            }

            String summary = responseJson.has("summary") ? responseJson.get("summary").asText() : "Pas de résumé généré";
            return ResponseEntity.ok(objectMapper.createObjectNode().put("summary", summary));

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(objectMapper.createObjectNode().put("error", e.getMessage()));
        }
    }
}
