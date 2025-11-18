package com.example.redaction.DTOs;

import lombok.Data;
import java.util.List;

@Data
public class CorrectionResponse {
    private Long documentId;
    private String originalText;
    private String correctedText;
    private Integer totalSuggestions;
    private List<SuggestionDTO> suggestions;
    private String status;
}