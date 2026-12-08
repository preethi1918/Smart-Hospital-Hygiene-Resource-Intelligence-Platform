package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.dto.WasteDtos;
import com.smarthospital.model.WasteCategoryConfig;
import com.smarthospital.model.enums.WasteCategory;
import com.smarthospital.model.enums.WasteWorkflowStatus;
import com.smarthospital.service.WasteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/waste")
public class WasteController {

    private final WasteService wasteService;

    public WasteController(WasteService wasteService) {
        this.wasteService = wasteService;
    }

    @GetMapping("/categories")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<WasteCategoryConfig>>> listCategories() {
        return ResponseEntity.ok(ApiResponse.success("Waste compliance categories fetched", wasteService.listCategories()));
    }

    @PostMapping("/categories")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR')")
    public ResponseEntity<ApiResponse<WasteCategoryConfig>> createCategory(
            @Valid @RequestBody WasteDtos.CategoryConfigRequest req) {
        return new ResponseEntity<>(ApiResponse.created("Waste category rule created",
                wasteService.saveCategory(null, req)), HttpStatus.CREATED);
    }

    @PutMapping("/categories/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR')")
    public ResponseEntity<ApiResponse<WasteCategoryConfig>> updateCategory(
            @PathVariable Long id,
            @Valid @RequestBody WasteDtos.CategoryConfigRequest req) {
        return ResponseEntity.ok(ApiResponse.success("Waste category rule updated",
                wasteService.saveCategory(id, req)));
    }

    @GetMapping("/bins")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<WasteDtos.BinResponse>>> listBins(
            @RequestParam(required = false) Integer wardId,
            @RequestParam(required = false) WasteCategory category) {
        return ResponseEntity.ok(ApiResponse.success("Waste bins fetched", wasteService.listBins(wardId, category)));
    }

    @PostMapping("/bins")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'CLEANING_STAFF')")
    public ResponseEntity<ApiResponse<WasteDtos.BinResponse>> createBin(
            @Valid @RequestBody WasteDtos.BinRequest req) {
        return new ResponseEntity<>(ApiResponse.created("Waste bin registered",
                wasteService.createOrUpdateBin(null, req)), HttpStatus.CREATED);
    }

    @PutMapping("/bins/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR')")
    public ResponseEntity<ApiResponse<WasteDtos.BinResponse>> updateBin(
            @PathVariable Long id,
            @Valid @RequestBody WasteDtos.BinRequest req) {
        return ResponseEntity.ok(ApiResponse.success("Waste bin updated", wasteService.createOrUpdateBin(id, req)));
    }

    @GetMapping("/logs")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'CLEANING_STAFF', 'AUDITOR', 'STORE_MANAGER')")
    public ResponseEntity<ApiResponse<List<WasteDtos.WasteLogResponse>>> listWasteLogs(
            @RequestParam(required = false) Integer wardId,
            @RequestParam(required = false) WasteCategory category,
            @RequestParam(required = false) WasteWorkflowStatus status) {
        return ResponseEntity.ok(ApiResponse.success("Waste disposal logs fetched",
                wasteService.listWasteLogs(wardId, category, status)));
    }

    @GetMapping("/stats")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats() {
        return ResponseEntity.ok(ApiResponse.success("Biomedical waste stats fetched", wasteService.getWasteStats()));
    }

    @PostMapping("/logs")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'CLEANING_STAFF', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<WasteDtos.WasteLogResponse>> recordWaste(
            @Valid @RequestBody WasteDtos.WasteLogRequest req) {
        return new ResponseEntity<>(ApiResponse.created("Biomedical waste manifest logged",
                wasteService.createWasteLog(req)), HttpStatus.CREATED);
    }

    @PatchMapping("/logs/{id}/segregate")
    @PreAuthorize("hasAnyRole('ADMIN', 'HYGIENE_SUPERVISOR', 'CLEANING_STAFF')")
    public ResponseEntity<ApiResponse<WasteDtos.WasteLogResponse>> verifySegregation(
            @PathVariable Long id,
            @RequestBody(required = false) WasteDtos.DisposeRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Segregation verified",
                wasteService.advanceWorkflow(id, WasteWorkflowStatus.SEGREGATED, body)));
    }

    @PatchMapping("/logs/{id}/collect")
    @PreAuthorize("hasAnyRole('ADMIN', 'HYGIENE_SUPERVISOR', 'CLEANING_STAFF')")
    public ResponseEntity<ApiResponse<WasteDtos.WasteLogResponse>> markCollected(
            @PathVariable Long id,
            @RequestBody(required = false) WasteDtos.DisposeRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Waste collected for CBWTF transfer",
                wasteService.advanceWorkflow(id, WasteWorkflowStatus.COLLECTED, body)));
    }

    @PatchMapping("/logs/{id}/dispose")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<WasteDtos.WasteLogResponse>> markDisposed(
            @PathVariable Long id,
            @RequestBody(required = false) WasteDtos.DisposeRequest body) {
        return ResponseEntity.ok(ApiResponse.success("Waste disposal finalized and bin reset",
                wasteService.advanceWorkflow(id, WasteWorkflowStatus.DISPOSED, body)));
    }
}
