package com.smarthospital.controller;

import com.smarthospital.dto.*;
import com.smarthospital.model.enums.EquipmentCategory;
import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.EquipmentStatus;
import com.smarthospital.service.EquipmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/equipment")
public class EquipmentController {

    private final EquipmentService equipmentService;

    public EquipmentController(EquipmentService equipmentService) {
        this.equipmentService = equipmentService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> create(@Valid @RequestBody EquipmentRequest request) {
        EquipmentResponse response = equipmentService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Medical equipment unit registered successfully", response));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<EquipmentResponse>>> getAll(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) EquipmentCategory category,
            @RequestParam(required = false) EquipmentStatus status,
            @RequestParam(required = false) EquipmentCondition condition,
            @RequestParam(required = false) Boolean maintenanceDue) {
        List<EquipmentResponse> list = equipmentService.getAll(keyword, category, status, condition, maintenanceDue);
        return ResponseEntity.ok(ApiResponse.success("Equipment inventory retrieved successfully", list));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<EquipmentStatsResponse>> getStats() {
        EquipmentStatsResponse stats = equipmentService.getStats();
        return ResponseEntity.ok(ApiResponse.success("Equipment analytics metrics retrieved successfully", stats));
    }

    @PostMapping("/detect-maintenance-due")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<List<EquipmentResponse>>> detectMaintenanceDue() {
        List<EquipmentResponse> flagged = equipmentService.detectAndFlagMaintenanceDue();
        return ResponseEntity.ok(ApiResponse.success("Automatic maintenance-due scan completed. " + flagged.size() + " equipment units flagged.", flagged));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> getById(@PathVariable Long id) {
        EquipmentResponse response = equipmentService.getById(id);
        return ResponseEntity.ok(ApiResponse.success("Equipment details retrieved successfully", response));
    }

    @GetMapping("/search/{identifier}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> getByIdentifier(@PathVariable String identifier) {
        EquipmentResponse response = equipmentService.getByCodeOrQr(identifier);
        return ResponseEntity.ok(ApiResponse.success("Equipment identified successfully", response));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<EquipmentResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody EquipmentRequest request) {
        EquipmentResponse response = equipmentService.update(id, request);
        return ResponseEntity.ok(ApiResponse.success("Equipment profile updated successfully", response));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        equipmentService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Equipment record decommissioned and retired successfully", null));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<EquipmentHistoryResponse>>> getHistory(@PathVariable Long id) {
        List<EquipmentHistoryResponse> history = equipmentService.getEquipmentHistory(id);
        return ResponseEntity.ok(ApiResponse.success("Equipment audit trail history retrieved successfully", history));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<EquipmentHistoryResponse>>> getAllHistory() {
        List<EquipmentHistoryResponse> history = equipmentService.getAllHistory();
        return ResponseEntity.ok(ApiResponse.success("All equipment lifecycle events retrieved successfully", history));
    }

    @GetMapping("/{id}/maintenance")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<MaintenanceLogResponse>>> getMaintenanceRecords(@PathVariable Long id) {
        List<MaintenanceLogResponse> records = equipmentService.getMaintenanceRecords(id);
        return ResponseEntity.ok(ApiResponse.success("Equipment maintenance logs retrieved successfully", records));
    }

    @PostMapping("/{id}/maintenance")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<MaintenanceLogResponse>> recordMaintenance(
            @PathVariable Long id,
            @Valid @RequestBody MaintenanceLogRequest request) {
        MaintenanceLogResponse record = equipmentService.recordMaintenance(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Maintenance record filed and equipment service log updated successfully", record));
    }
}
