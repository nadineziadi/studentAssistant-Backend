package com.example.plagiat.service;

import com.example.plagiat.dto.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PythonModelClient {
    @Value("${python.service.url}")
    private String pythonServiceUrl;

    private final RestTemplate restTemplate;

    public PythonModelClient() {
        this.restTemplate = new RestTemplate();
    }

    public EmbeddingResponse getEmbedding(String text) {
        String url = pythonServiceUrl + "/embed";
        EmbeddingRequest request = new EmbeddingRequest();
        request.setText(text);
        return restTemplate.postForObject(url, request, EmbeddingResponse.class);
    }

    public SimilarityResponse calculateSimilarity(List<Double> emb1, List<Double> emb2) {
        String url = pythonServiceUrl + "/similarity";
        SimilarityRequest request = new SimilarityRequest();
        request.setEmbedding1(emb1);
        request.setEmbedding2(emb2);
        return restTemplate.postForObject(url, request, SimilarityResponse.class);
    }

    public BatchSimilarityResponse calculateBatchSimilarity(
            List<Double> queryEmb, List<List<Double>> dbEmbs) {
        String url = pythonServiceUrl + "/batch-similarity";
        BatchSimilarityRequest request = new BatchSimilarityRequest();
        request.setQueryEmbedding(queryEmb);
        request.setDatabaseEmbeddings(dbEmbs);
        return restTemplate.postForObject(url, request, BatchSimilarityResponse.class);
    }

    public LanguageDetectionResponse detectLanguage(String text) {
        String url = pythonServiceUrl + "/detect-language";
        Map<String, String> requestBody = new HashMap<>();
        requestBody.put("text", text);
        return restTemplate.postForObject(url, requestBody, LanguageDetectionResponse.class);
    }

    /**
     * Get detailed chunk-by-chunk similarity analysis with custom threshold
     * @param text1 First document text
     * @param text2 Second document text
     * @param threshold Similarity threshold (0.0 to 1.0)
     * @return DetailedSimilarityResponse containing chunks and overall similarity
     */
    public DetailedSimilarityResponse getDetailedSimilarity(String text1, String text2, Double threshold) {
        String url = pythonServiceUrl + "/detailed-similarity";
        Map<String, Object> request = new HashMap<>();
        request.put("text1", text1);
        request.put("text2", text2);
        request.put("chunkSize", 500);
        request.put("threshold", threshold);
        return restTemplate.postForObject(url, request, DetailedSimilarityResponse.class);
    }

    /**
     * Get detailed chunk-by-chunk similarity analysis with default threshold (0.75)
     * @param text1 First document text
     * @param text2 Second document text
     * @return DetailedSimilarityResponse containing chunks and overall similarity
     */
    public DetailedSimilarityResponse getDetailedSimilarity(String text1, String text2) {
        return getDetailedSimilarity(text1, text2, 0.70);
    }
}