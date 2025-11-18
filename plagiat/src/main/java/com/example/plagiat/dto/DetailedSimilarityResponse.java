package com.example.plagiat.dto;

import lombok.Data;

import java.util.List;

@Data
public class DetailedSimilarityResponse {
    private Double overallSimilarity;      // Max similarity (highest chunk)
    private Double averageSimilarity;      // NEW: Average similarity across all chunks
    private Double maxSimilarity;          // Same as overallSimilarity
    private Integer totalComparisons;      // Number of chunks compared
    private Integer matchesFound;          // Number of chunks above threshold
    private Integer totalChunksText1;      // Total chunks in document 1
    private Integer totalChunksText2;      // Total chunks in document 2
    private Double threshold;              // Threshold used
    private List<ChunkMatch> chunks;
}
