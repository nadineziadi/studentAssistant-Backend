
package com.example.cvoptimiser.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CvResponseDTO {
    private boolean success;
    private Map<String, Object> analysis;// maintenant c’est un JSON Map
    private String model;
    private int originalLength;
}

