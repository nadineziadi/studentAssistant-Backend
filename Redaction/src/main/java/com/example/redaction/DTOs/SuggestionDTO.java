package com.example.redaction.DTOs;

import com.example.redaction.entity.SuggestionType;
import lombok.Data;

@Data
public class SuggestionDTO {
    private SuggestionType type;
    private String original;
    private String correction;
    private String rule;
    private Integer startPosition;
    private Integer endPosition;
}
