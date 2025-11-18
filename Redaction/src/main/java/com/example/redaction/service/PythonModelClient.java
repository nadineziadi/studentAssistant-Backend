package com.example.redaction.service;

import com.example.redaction.DTOs.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class PythonModelClient {

    @Value("${python.service.url}")
    private String pythonServiceUrl;

    private final RestTemplate restTemplate;

    public PythonModelClient() {
        this.restTemplate = new RestTemplate();
    }

    public GrammarCorrectionResponse correctGrammar(String text) {
        String url = pythonServiceUrl + "/grammar";
        TextCorrectionRequest request = new TextCorrectionRequest();
        request.setText(text);
        return restTemplate.postForObject(url, request, GrammarCorrectionResponse.class);
    }

    public TranslationResponse translateEnToFr(String text) {
        String url = pythonServiceUrl + "/translate/en-fr";
        TextCorrectionRequest request = new TextCorrectionRequest();
        request.setText(text);
        return restTemplate.postForObject(url, request, TranslationResponse.class);
    }

    public TranslationResponse translateFrToEn(String text) {
        String url = pythonServiceUrl + "/translate/fr-en";
        TextCorrectionRequest request = new TextCorrectionRequest();
        request.setText(text);
        return restTemplate.postForObject(url, request, TranslationResponse.class);
    }

    public ParaphraseResponse paraphrase(String text) {
        String url = pythonServiceUrl + "/paraphrase";
        TextCorrectionRequest request = new TextCorrectionRequest();
        request.setText(text);
        return restTemplate.postForObject(url, request, ParaphraseResponse.class);
    }
}
