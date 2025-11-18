package com.example.plagiat.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Data
public class PlagiarismReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long essayId;
    private Double overallPlagiarismScore;
    private LocalDateTime checkedAt;

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL)
    private List<PlagiarismMatch> matches;
}
