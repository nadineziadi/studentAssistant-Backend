package com.example.plagiat.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Data
public class Thesis {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String username;
    private String title;

    @Column(columnDefinition = "LONGTEXT")
    @JsonIgnore  // Don't send this to frontend - too large
    private String content;  // Extracted text from PDF

    @Column(columnDefinition = "LONGTEXT")
    @JsonIgnore  // Don't send this to frontend - too large
    private String embedding;  // Vector embedding

    private String fileName;
    private LocalDateTime uploadedAt;

    // NEW: Add these fields to cache last plagiarism check results
    private Double lastCheckScore;  // Store the overallSimilarityScore here
    private LocalDateTime lastCheckedAt;  // When was it last checked

    @OneToMany(mappedBy = "thesis", cascade = CascadeType.ALL)
    @JsonIgnore  // Don't send this to frontend - too large
    private List<ThesisPlagiarismReport> reports = new ArrayList<>();
}
