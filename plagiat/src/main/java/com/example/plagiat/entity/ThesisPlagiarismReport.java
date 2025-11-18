package com.example.plagiat.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Data
public class ThesisPlagiarismReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "thesis_id")
    @JsonIgnore  // Don't send this to frontend - too large
    private Thesis thesis;

    // Add this field so frontend still knows which thesis
    @Column(name = "thesis_id", insertable = false, updatable = false)
    private Long thesisId;

    private Double overallSimilarityScore;
    private LocalDateTime checkedAt;
    private String status;

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL)
    private List<ThesisPlagiarismMatch> matches;
}
