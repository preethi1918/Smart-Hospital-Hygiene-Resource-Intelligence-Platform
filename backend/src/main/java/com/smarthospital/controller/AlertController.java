package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.model.enums.AlertSeverity;
import com.smarthospital.model.enums.AlertStatus;
import com.smarthospital.model.enums.AlertType;
import com.smarthospital.service.AlertService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/system-alerts")
public class AlertController {

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAlerts(
            @RequestParam(required = false) AlertStatus status,
            @RequestParam(required = false) AlertSeverity severity,
            @RequestParam(required = false) AlertType alertType,
            @RequestParam(required = false) Integer wardId) {
        return ResponseEntity.ok(ApiResponse.success("Smart alerts fetched",
                alertService.listAlerts(status, severity, alertType, wardId)));
    }

    @GetMapping("/stats")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats() {
        return ResponseEntity.ok(ApiResponse.success("Alert summary fetched", alertService.getAlertStats()));
    }

    @PostMapping("/evaluate")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> evaluateAlerts() {
        return ResponseEntity.ok(ApiResponse.success("Operational alert evaluation completed",
                alertService.evaluateAllOperationalAlerts()));
    }

    @PatchMapping("/{id}/acknowledge")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> acknowledge(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Alert acknowledged", alertService.acknowledgeAlert(id)));
    }

    @PatchMapping("/{id}/resolve")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resolve(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.success("Alert resolved",
                alertService.resolveAlert(id, body != null ? body.get("resolutionNotes") : null)));
    }
}
