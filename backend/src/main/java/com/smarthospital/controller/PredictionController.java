package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.service.PredictionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/predictions")
public class PredictionController {

    private final PredictionService predictionService;

    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> generatePredictions() {
        return ResponseEntity.ok(ApiResponse.success("Predictive intelligence run completed",
                predictionService.generateComprehensivePredictions()));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHistory(
            @RequestParam(required = false) String predictionType) {
        return ResponseEntity.ok(ApiResponse.success("Prediction history fetched",
                predictionService.getStoredPredictions(predictionType)));
    }

    @GetMapping("/metrics")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getModelMetrics() {
        return ResponseEntity.ok(ApiResponse.success("ML model training & evaluation metrics fetched",
                predictionService.getModelMetrics()));
    }

    @PostMapping("/retrain")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> retrainModels() {
        return ResponseEntity.ok(ApiResponse.success("ML retraining request processed",
                predictionService.triggerRetrain()));
    }
}
