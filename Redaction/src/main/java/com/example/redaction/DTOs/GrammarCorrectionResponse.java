package com.example.redaction.DTOs;

import lombok.Data;

@Data
public class GrammarCorrectionResponse {
    private String original;
    private String corrected;
}