package com.example.plagiat.dto;

import lombok.Data;

import java.util.List;

@Data
public class BatchSimilarityResponse {
    private List<Double> similarities;

}
