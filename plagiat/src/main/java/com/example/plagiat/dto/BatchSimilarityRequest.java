package com.example.plagiat.dto;

import lombok.Data;

import java.util.List;

@Data
public class BatchSimilarityRequest {
    private List<Double> queryEmbedding;
    private List<List<Double>> databaseEmbeddings;
}
