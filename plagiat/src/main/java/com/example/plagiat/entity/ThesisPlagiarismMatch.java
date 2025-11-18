package com.example.plagiat.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;

@Entity
@Data
public class ThesisPlagiarismMatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JsonIgnore  // CRITICAL: Break circular reference back to Report
    private ThesisPlagiarismReport report;

    private Long matchedThesisId;
    private String matchedThesisTitle;
    private String matchedStudentId;
    private Double similarityScore;
}
