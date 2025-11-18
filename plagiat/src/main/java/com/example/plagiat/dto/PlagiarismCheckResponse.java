package com.example.plagiat.dto;

import lombok.Data;

import java.util.List;

@Data
public class PlagiarismCheckResponse {
    private Long essayId;
    private String riskLevel; // Make sure this exists
    private Double overallPlagiarismScore;
    private List<MatchDetail> matches;
    private String status;
    private List<String> recommendations; // Make sure this exists
    private List<ReformulationExample> reformulationExamples; // NEW FIELD
    private Integer matchesFound;
    private Integer totalEssaysCompared;

    @Data
    public static class ReformulationExample {
        private String original;
        private String reformulated;
        private String explanation;
    }
}


