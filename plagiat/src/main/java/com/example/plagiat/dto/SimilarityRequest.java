package com.example.plagiat.dto;

import lombok.Data;

import java.util.List;

@Data
public class SimilarityRequest {
    private List<Double> embedding1;
    private List<Double> embedding2;
}
