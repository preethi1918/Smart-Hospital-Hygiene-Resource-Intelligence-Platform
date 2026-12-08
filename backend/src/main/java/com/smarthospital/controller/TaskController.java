package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.model.enums.TaskPriority;
import com.smarthospital.model.enums.TaskStatus;
import com.smarthospital.model.enums.TaskType;
import com.smarthospital.service.UnifiedTaskService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final UnifiedTaskService unifiedTaskService;

    public TaskController(UnifiedTaskService unifiedTaskService) {
        this.unifiedTaskService = unifiedTaskService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTasks(
            @RequestParam(required = false) TaskType taskType,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) Integer wardId,
            @RequestParam(required = false) Long assignedToUserId,
            @RequestParam(required = false) Boolean overdueOnly) {
        return ResponseEntity.ok(ApiResponse.success("Hospital tasks fetched",
                unifiedTaskService.listTasks(taskType, priority, status, wardId, assignedToUserId, overdueOnly)));
    }

    @GetMapping("/workload")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getWorkloadSummary() {
        return ResponseEntity.ok(ApiResponse.success("Staff workload summary fetched",
                unifiedTaskService.getWorkloadSummary()));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR', 'CLEANING_STAFF', 'MAINTENANCE_STAFF', 'STORE_MANAGER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTask(@RequestBody Map<String, Object> body) {
        return new ResponseEntity<>(ApiResponse.created("Staff task created",
                unifiedTaskService.createTask(body)), HttpStatus.CREATED);
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'HYGIENE_SUPERVISOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> assignTask(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        Long userId = body.get("assignedToUserId") != null ? Long.valueOf(body.get("assignedToUserId").toString()) : null;
        TaskPriority prio = body.get("priority") != null ? TaskPriority.valueOf(body.get("priority").toString().toUpperCase()) : null;
        LocalDateTime deadline = body.get("deadlineAt") != null && !body.get("deadlineAt").toString().isBlank()
                ? LocalDateTime.parse(body.get("deadlineAt").toString()) : null;
        return ResponseEntity.ok(ApiResponse.success("Task assigned",
                unifiedTaskService.assignTask(id, userId, prio, deadline)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        TaskStatus status = TaskStatus.valueOf(body.get("status").trim().toUpperCase());
        return ResponseEntity.ok(ApiResponse.success("Task status updated",
                unifiedTaskService.updateStatus(id, status, body.get("notes"))));
    }
}
