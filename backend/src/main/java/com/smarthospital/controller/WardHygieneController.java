package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.service.WardHygieneService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ward-hygiene")
public class WardHygieneController {

    private final WardHygieneService wardHygieneService;

    public WardHygieneController(WardHygieneService wardHygieneService) {
        this.wardHygieneService = wardHygieneService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAllWardHygiene() {
        return ResponseEntity.ok(ApiResponse.success("Ward hygiene intelligence scores calculated",
                wardHygieneService.computeAllWardHygiene()));
    }

    @GetMapping("/{wardId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getWardHygieneDetail(@PathVariable Integer wardId) {
        return ResponseEntity.ok(ApiResponse.success("Ward hygiene intelligence detail fetched",
                wardHygieneService.getWardHygieneDetail(wardId)));
    }

    @PostMapping("/snapshot")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> snapshotAll() {
        return ResponseEntity.ok(ApiResponse.success("Ward hygiene historical snapshot persisted",
                wardHygieneService.recordAllWardSnapshots()));
    }
}
