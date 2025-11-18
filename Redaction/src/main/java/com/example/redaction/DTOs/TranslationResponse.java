package com.example.redaction.DTOs;

import lombok.Data;

@Data
public class TranslationResponse {
    private String original;
    private String translated;
}