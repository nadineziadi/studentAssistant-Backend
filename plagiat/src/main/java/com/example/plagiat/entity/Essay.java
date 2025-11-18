package com.example.plagiat.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Entity
@Data
public class Essay {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;          // numeric id from users table (nullable if you don't include)
    private String username;      // the username (subject) from the token
    private String subject;           // e.g., "Literature", "History", "Computer Science"
    private String title;

    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(columnDefinition = "TEXT")
    private String embedding; // JSON array as string

    private LocalDateTime submittedAt;
    private Boolean isPlagiarismChecked;
    private String language;          // e.g., "en", "fr"

}
