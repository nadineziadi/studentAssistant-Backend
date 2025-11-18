package com.example.cvoptimiser.controller;

import com.example.cvoptimiser.dto.CvRequestDTO;
import com.example.cvoptimiser.dto.CvResponseDTO;
import com.example.cvoptimiser.services.CvService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/cv")
@CrossOrigin(origins = "*")
public class CvController {

    @Autowired
    private CvService cvService;

    // Analyse d’un texte (copié/collé depuis Angular)
    @PostMapping("/analyze")
    public CvResponseDTO analyzeCv(@RequestBody CvRequestDTO requestDTO) {
        return cvService.analyzeCv(requestDTO);
    }

    // Analyse d’un fichier PDF ou DOCX
    @PostMapping("/analyze-file")
    public ResponseEntity<?> analyzeCvFile(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("File is missing");
        }

        try {
            CvResponseDTO response = cvService.analyzeCvFile(file);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Error analyzing CV file: " + e.getMessage());
        }
    }
}
