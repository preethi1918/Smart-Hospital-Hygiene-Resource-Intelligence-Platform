package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.model.Inventory;
import com.smarthospital.model.Room;
import com.smarthospital.model.enums.EquipmentStatus;
import com.smarthospital.model.enums.ReadinessStatus;
import com.smarthospital.model.enums.TaskStatus;
import com.smarthospital.repository.*;
import com.smarthospital.service.AuditService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/operations")
public class HospitalOperationsController {

    private final TaskRepository taskRepository;
    private final EquipmentRepository equipmentRepository;
    private final InventoryRepository inventoryRepository;
    private final AuditLogRepository auditLogRepository;
    private final RoomRepository roomRepository;
    private final LinenRepository linenRepository;
    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final AuditService auditService;

    public HospitalOperationsController(TaskRepository taskRepository,
                                      EquipmentRepository equipmentRepository,
                                      InventoryRepository inventoryRepository,
                                      AuditLogRepository auditLogRepository,
                                      RoomRepository roomRepository,
                                      LinenRepository linenRepository,
                                      MaintenanceRequestRepository maintenanceRequestRepository,
                                      AuditService auditService) {
        this.taskRepository = taskRepository;
        this.equipmentRepository = equipmentRepository;
        this.inventoryRepository = inventoryRepository;
        this.auditLogRepository = auditLogRepository;
        this.roomRepository = roomRepository;
        this.linenRepository = linenRepository;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.auditService = auditService;
    }

    @GetMapping("/admin/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAdminOverview() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("module", "System Administration & Hospital Master Governance");
        data.put("totalRooms", roomRepository.count());
        data.put("totalEquipment", equipmentRepository.count());
        data.put("totalTasks", taskRepository.count());
        data.put("auditEntriesCount", auditLogRepository.count());
        return ResponseEntity.ok(ApiResponse.success("Admin overview access granted", data));
    }

    @GetMapping("/cleaning/tasks")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCleaningTasks() {
        long activeCount = taskRepository.countByStatusIn(
                List.of(TaskStatus.PENDING, TaskStatus.ASSIGNED, TaskStatus.IN_PROGRESS, TaskStatus.OVERDUE));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("activeCleaningTasksCount", activeCount);
        data.put("totalTasksCount", taskRepository.count());
        return ResponseEntity.ok(ApiResponse.success("Cleaning tasks retrieved successfully", data));
    }

    @PostMapping("/cleaning/log")
    @PreAuthorize("hasAnyRole('ADMIN', 'CLEANING_STAFF')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> performCleaningLog(@RequestBody(required = false) Map<String, Object> body) {
        auditService.logAction("OPERATIONS_CLEANING_LOGGED", "CLEANING", "OPS", "Operational cleaning event logged");
        return ResponseEntity.ok(ApiResponse.success(
                "Cleaning log recorded successfully by cleaning personnel",
                Map.of("logStatus", "RECORDED")
        ));
    }

    @PostMapping("/linen/dispatch")
    @PreAuthorize("hasAnyRole('ADMIN', 'CLEANING_STAFF')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dispatchLinen(@RequestBody(required = false) Map<String, Object> body) {
        auditService.logAction("OPERATIONS_LINEN_DISPATCH", "LINEN", "OPS", "Linen dispatch recorded via operations API");
        return ResponseEntity.ok(ApiResponse.success(
                "Linen dispatch processed successfully",
                Map.of("dispatchStatus", "DISPATCHED", "totalTrackedLinen", linenRepository.count())
        ));
    }

    @GetMapping("/equipment/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'MAINTENANCE_STAFF', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getEquipmentStatus() {
        long operational = equipmentRepository.findAll().stream()
                .filter(e -> e.getStatus() == EquipmentStatus.AVAILABLE || e.getStatus() == EquipmentStatus.IN_USE)
                .count();
        return ResponseEntity.ok(ApiResponse.success(
                "Equipment status retrieved successfully",
                Map.of("operationalEquipmentCount", operational, "totalEquipmentCount", equipmentRepository.count())
        ));
    }

    @PostMapping("/maintenance/schedule")
    @PreAuthorize("hasAnyRole('ADMIN', 'MAINTENANCE_STAFF')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> scheduleMaintenance(@RequestBody(required = false) Map<String, Object> body) {
        auditService.logAction("OPERATIONS_MAINTENANCE_SCHEDULED", "MAINTENANCE_REQUEST", "OPS",
                "Maintenance scheduling event logged via operations endpoint");
        return ResponseEntity.ok(ApiResponse.success(
                "Equipment maintenance scheduled successfully",
                Map.of("maintenanceStatus", "SCHEDULED", "totalRequests", maintenanceRequestRepository.count())
        ));
    }

    @GetMapping("/inventory/stock")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'STORE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getInventoryStock() {
        long totalUnits = inventoryRepository.findAll().stream()
                .mapToLong(i -> i.getCurrentStock() != null ? i.getCurrentStock() : 0)
                .sum();
        return ResponseEntity.ok(ApiResponse.success(
                "Inventory stock level retrieved successfully",
                Map.of("totalItemsInStock", totalUnits, "totalSkus", inventoryRepository.count())
        ));
    }

    @PostMapping("/inventory/restock")
    @PreAuthorize("hasAnyRole('ADMIN', 'STORE_MANAGER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> restockInventory(@RequestBody(required = false) Map<String, Object> body) {
        auditService.logAction("OPERATIONS_INVENTORY_RESTOCK", "INVENTORY", "OPS",
                "Inventory restock recorded via operations endpoint");
        return ResponseEntity.ok(ApiResponse.success(
                "Inventory restock executed successfully",
                Map.of("restockStatus", "COMPLETED")
        ));
    }

    @GetMapping("/audit/logs")
    @PreAuthorize("hasAnyRole('ADMIN', 'AUDITOR', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getAuditLogs() {
        return ResponseEntity.ok(ApiResponse.success(
                "Audit logs retrieved successfully for inspection",
                Map.of("auditEntriesCount", auditLogRepository.count())
        ));
    }

    @GetMapping("/manager/dashboard")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getManagerDashboard() {
        List<Room> rooms = roomRepository.findAll();
        long occupied = rooms.stream().filter(r -> r.getReadinessStatus() == ReadinessStatus.OCCUPIED).count();
        double rate = rooms.isEmpty() ? 0.0 : Math.round((occupied * 1000.0) / rooms.size()) / 10.0;
        return ResponseEntity.ok(ApiResponse.success(
                "Hospital Manager dashboard retrieved successfully",
                Map.of("hospitalWardOccupancyRate", rate + "%", "totalRooms", rooms.size(), "occupiedRooms", occupied)
        ));
    }
}
