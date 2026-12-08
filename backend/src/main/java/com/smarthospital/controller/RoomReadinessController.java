package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.service.RoomReadinessService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/readiness")
public class RoomReadinessController {

    private final RoomReadinessService readinessService;

    public RoomReadinessController(RoomReadinessService readinessService) {
        this.readinessService = readinessService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> evaluateAll(
            @RequestParam(required = false) Integer wardId) {
        return ResponseEntity.ok(ApiResponse.success("Room readiness intelligence calculated",
                readinessService.evaluateAllRooms(wardId)));
    }

    @GetMapping("/rooms/{roomId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> evaluateRoom(
            @PathVariable Long roomId,
            @RequestParam(defaultValue = "false") boolean save) {
        return ResponseEntity.ok(ApiResponse.success("Room readiness details calculated",
                readinessService.evaluateRoomById(roomId, save)));
    }

    @PostMapping("/rooms/{roomId}/mark-ready")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'CLEANING_STAFF')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markRoomReady(@PathVariable Long roomId) {
        return ResponseEntity.ok(ApiResponse.success("Room certified READY_FOR_USE",
                readinessService.markRoomReady(roomId)));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getHistory(
            @RequestParam(required = false) Long roomId) {
        return ResponseEntity.ok(ApiResponse.success("Room readiness history fetched",
                readinessService.getReadinessHistory(roomId)));
    }
}
