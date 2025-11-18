package com.example.plagiat.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LanguageDetectionResponse {
    private String detectedLanguage;
    private double confidence;
}
