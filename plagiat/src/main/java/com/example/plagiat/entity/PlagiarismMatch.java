package com.example.plagiat.entity;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Data
public class PlagiarismMatch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "report_id")
    private PlagiarismReport report;

    private Long matchedEssayId;
    private Double similarityScore;
    private String matchedStudentId;
}
