package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.service.SettingsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getAllSettings() {
        return ResponseEntity.ok(ApiResponse.success("Hospital system settings fetched", settingsService.getAllSettings()));
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> updateSettings(@RequestBody Map<String, String> updates) {
        return ResponseEntity.ok(ApiResponse.success("Hospital system settings saved", settingsService.updateSettings(updates)));
    }
}
