package com.example.plagiat.dto;

import lombok.Data;

@Data
public class MatchDetail {
    private Long matchedEssayId;
    private String matchedStudentId;
    private Double similarityScore;
    private String title;
    private String subject;
    private String language; // optional
}
