package com.example.plagiat.dto;

import lombok.Data;

@Data
public class EssaySubmissionRequest {
    private String studentId;
    private String studentName;
    private String subject;
    private String language; // optional

    private String title;
    private String content;
}
