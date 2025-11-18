package com.example.redaction.entity;

import jakarta.persistence.*;
import lombok.Data;

@Entity
@Data
@Table(name = "suggestions")
public class Suggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "report_id")
    private CorrectionReport report;

    @Enumerated(EnumType.STRING)
    private SuggestionType type;

    @Column(columnDefinition = "TEXT")
    private String original;

    @Column(columnDefinition = "TEXT")
    private String correction;

    private String rule;

    private Integer startPosition;
    private Integer endPosition;
}