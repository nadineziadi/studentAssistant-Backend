package com.example.plagiat.dto;

import lombok.Data;

@Data
public class ChunkMatch {
    private String text1Chunk;
    private String text2Chunk;
    private Double similarity;
    private ChunkPosition position1;
    private ChunkPosition position2;
    private Integer wordCount1;
    private Integer wordCount2;
}
