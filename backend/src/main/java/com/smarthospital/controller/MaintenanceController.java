package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.dto.MaintenanceDtos;
import com.smarthospital.model.enums.MaintenancePriority;
import com.smarthospital.model.enums.MaintenanceRequestStatus;
import com.smarthospital.service.MaintenanceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/maintenance")
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    public MaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF', 'HYGIENE_SUPERVISOR', 'AUDITOR', 'CLEANING_STAFF', 'STORE_MANAGER')")
    public ResponseEntity<ApiResponse<List<MaintenanceDtos.Response>>> listRequests(
            @RequestParam(required = false) MaintenanceRequestStatus status,
            @RequestParam(required = false) MaintenancePriority priority,
            @RequestParam(required = false) Long equipmentId,
            @RequestParam(required = false) Integer wardId) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance requests fetched",
                maintenanceService.listRequests(status, priority, equipmentId, wardId)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<MaintenanceDtos.Response>> getRequest(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance request fetched", maintenanceService.getRequest(id)));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats() {
        return ResponseEntity.ok(ApiResponse.success("Maintenance stats fetched", maintenanceService.getMaintenanceStats()));
    }

    @GetMapping("/preventive")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getPreventiveSchedules() {
        return ResponseEntity.ok(ApiResponse.success("Preventive schedules fetched", maintenanceService.getPreventiveSchedules()));
    }

    @GetMapping("/downtime")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getDowntimeHistory() {
        return ResponseEntity.ok(ApiResponse.success("Downtime history fetched", maintenanceService.getDowntimeHistory()));
    }

    @PostMapping("/requests")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF', 'HYGIENE_SUPERVISOR')")
    public ResponseEntity<ApiResponse<MaintenanceDtos.Response>> createRequest(
            @Valid @RequestBody MaintenanceDtos.CreateRequest request) {
        return new ResponseEntity<>(ApiResponse.created("Maintenance request created",
                maintenanceService.createRequest(request, false)), HttpStatus.CREATED);
    }

    @PostMapping("/fault")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<MaintenanceDtos.Response>> reportFault(
            @Valid @RequestBody MaintenanceDtos.CreateRequest request) {
        return new ResponseEntity<>(ApiResponse.created("Equipment fault reported",
                maintenanceService.createRequest(request, true)), HttpStatus.CREATED);
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<MaintenanceDtos.Response>> assignOrSchedule(
            @PathVariable Long id,
            @RequestBody MaintenanceDtos.AssignRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance request assigned/scheduled",
                maintenanceService.assignAndSchedule(id, request)));
    }

    @PatchMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('ADMIN', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<MaintenanceDtos.Response>> startWork(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance work started",
                maintenanceService.startMaintenance(id)));
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<MaintenanceDtos.Response>> completeWork(
            @PathVariable Long id,
            @RequestBody(required = false) MaintenanceDtos.CompleteRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Maintenance completed and equipment certified",
                maintenanceService.completeMaintenance(id, request != null ? request : new MaintenanceDtos.CompleteRequest())));
    }
}
