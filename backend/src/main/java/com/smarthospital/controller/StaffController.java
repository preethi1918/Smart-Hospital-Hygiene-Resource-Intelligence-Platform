package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.model.enums.RoleCode;
import com.smarthospital.model.enums.UserStatus;
import com.smarthospital.service.StaffService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/staff")
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'MAINTENANCE_STAFF', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listStaff(
            @RequestParam(required = false) RoleCode roleCode,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(ApiResponse.success("Hospital staff directory fetched",
                staffService.listStaff(roleCode, status, department, search)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStaffProfile(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Staff profile & activity history fetched",
                staffService.getStaffProfileAndHistory(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerStaff(@RequestBody Map<String, String> payload) {
        return new ResponseEntity<>(ApiResponse.created("Staff member registered",
                staffService.registerStaff(payload)), HttpStatus.CREATED);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateStatus(
            @PathVariable Long id,
            @RequestParam UserStatus status) {
        return ResponseEntity.ok(ApiResponse.success("Staff status updated",
                staffService.updateStaffStatus(id, status)));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateRole(
            @PathVariable Long id,
            @RequestParam RoleCode roleCode) {
        return ResponseEntity.ok(ApiResponse.success("Staff role updated",
                staffService.updateStaffRole(id, roleCode)));
    }
}
