package com.example.redaction.DTOs;

import lombok.Data;
import java.util.List;

@Data
public class ParaphraseResponse {
    private String original;
    private List<String> reformulations;
}