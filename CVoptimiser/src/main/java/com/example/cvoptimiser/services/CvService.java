
package com.example.cvoptimiser.services;

import com.example.cvoptimiser.dto.CvRequestDTO;
import com.example.cvoptimiser.dto.CvResponseDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@Service
public class CvService {

    private static final Logger logger = LoggerFactory.getLogger(CvService.class);

    private final String FLASK_API_TEXT_URL = "http://localhost:5001/analyze-cv";
    private final String FLASK_API_FILE_URL = "http://localhost:5001/analyze-cv-file";

    private final RestTemplate restTemplate;
    private final ObjectMapper mapper;

    public CvService() {
        this.restTemplate = new RestTemplate();
        this.mapper = new ObjectMapper();
    }

    public CvResponseDTO analyzeCv(CvRequestDTO requestDTO) {
        logger.info("Analyzing CV text, length: {}", requestDTO.getText().length());

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            HttpEntity<CvRequestDTO> requestEntity = new HttpEntity<>(requestDTO, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    FLASK_API_TEXT_URL,
                    HttpMethod.POST,
                    requestEntity,
                    String.class
            );

            logger.info("Flask response status: {}", response.getStatusCode());

            return parseFlaskResponse(response.getBody(), requestDTO.getText().length());

        } catch (Exception e) {
            logger.error("Error analyzing CV text", e);
            return createErrorResponse("Erreur lors de l'analyse: " + e.getMessage(), requestDTO.getText().length());
        }
    }

    public CvResponseDTO analyzeCvFile(MultipartFile file) throws Exception {
        logger.info("Analyzing CV file: {}, size: {}", file.getOriginalFilename(), file.getSize());

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            });

            HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(body, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    FLASK_API_FILE_URL,
                    HttpMethod.POST,
                    requestEntity,
                    String.class
            );

            logger.info("Flask response status: {}", response.getStatusCode());

            return parseFlaskResponse(response.getBody(), (int) file.getSize());

        } catch (Exception e) {
            logger.error("Error analyzing CV file", e);
            return createErrorResponse("Erreur lors de l'analyse du fichier: " + e.getMessage(), (int) file.getSize());
        }
    }

    private CvResponseDTO parseFlaskResponse(String responseBody, int originalLength) {
        try {
            logger.debug("Parsing Flask response...");

            Map<String, Object> fullResponse = mapper.readValue(responseBody, Map.class);

            Boolean flaskSuccess = (Boolean) fullResponse.get("success");
            if (flaskSuccess != null && !flaskSuccess) {
                String error = (String) fullResponse.getOrDefault("error", "Erreur inconnue de Flask");
                return createErrorResponse(error, originalLength);
            }

            // L'analyse est maintenant du TEXTE SIMPLE
            String analysisText = (String) fullResponse.get("analysis");

            // Créer un Map simple pour Angular
            Map<String, Object> analysisMap = new HashMap<>();
            analysisMap.put("text", analysisText);  // Le texte lisible complet

            CvResponseDTO responseDTO = new CvResponseDTO();
            responseDTO.setSuccess(true);
            responseDTO.setAnalysis(analysisMap);
            responseDTO.setModel((String) fullResponse.getOrDefault("model", "llama3.2"));
            responseDTO.setOriginalLength(originalLength);

            logger.info("Successfully parsed Flask response");
            return responseDTO;

        } catch (Exception e) {
            logger.error("Error parsing Flask response", e);
            return createErrorResponse("Erreur lors du parsing de la réponse: " + e.getMessage(), originalLength);
        }
    }

    private CvResponseDTO createErrorResponse(String errorMessage, int originalLength) {
        CvResponseDTO responseDTO = new CvResponseDTO();
        responseDTO.setSuccess(false);

        Map<String, Object> errorAnalysis = new HashMap<>();
        errorAnalysis.put("text", "❌ ERREUR\n\n" + errorMessage);

        responseDTO.setAnalysis(errorAnalysis);
        responseDTO.setModel("llama3.2");
        responseDTO.setOriginalLength(originalLength);

        return responseDTO;
    }
}