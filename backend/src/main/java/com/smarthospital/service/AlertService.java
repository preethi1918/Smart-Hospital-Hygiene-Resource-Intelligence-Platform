package com.smarthospital.service;

import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import com.smarthospital.security.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AlertService {

    private final AlertRepository alertRepository;
    private final TaskRepository taskRepository;
    private final CleaningScheduleRepository cleaningScheduleRepository;
    private final InventoryRepository inventoryRepository;
    private final LinenRepository linenRepository;
    private final EquipmentRepository equipmentRepository;
    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final RoomRepository roomRepository;
    private final WardRepository wardRepository;
    private final WasteBinRepository wasteBinRepository;
    private final SettingsService settingsService;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public AlertService(AlertRepository alertRepository,
                        TaskRepository taskRepository,
                        CleaningScheduleRepository cleaningScheduleRepository,
                        InventoryRepository inventoryRepository,
                        LinenRepository linenRepository,
                        EquipmentRepository equipmentRepository,
                        MaintenanceRequestRepository maintenanceRequestRepository,
                        RoomRepository roomRepository,
                        WardRepository wardRepository,
                        WasteBinRepository wasteBinRepository,
                        SettingsService settingsService,
                        UserRepository userRepository,
                        AuditService auditService) {
        this.alertRepository = alertRepository;
        this.taskRepository = taskRepository;
        this.cleaningScheduleRepository = cleaningScheduleRepository;
        this.inventoryRepository = inventoryRepository;
        this.linenRepository = linenRepository;
        this.equipmentRepository = equipmentRepository;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.roomRepository = roomRepository;
        this.wardRepository = wardRepository;
        this.wasteBinRepository = wasteBinRepository;
        this.settingsService = settingsService;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAlerts(AlertStatus status, AlertSeverity severity, AlertType alertType, Integer wardId) {
        return alertRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(a -> status == null || a.getStatus() == status)
                .filter(a -> severity == null || a.getSeverity() == severity)
                .filter(a -> alertType == null || a.getAlertType() == alertType)
                .filter(a -> wardId == null || (a.getWard() != null && a.getWard().getWardId().equals(wardId)))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> evaluateAllOperationalAlerts() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now();
        int expiryWarnDays = settingsService.getInt("inventory.expiry_warning_days", 30);
        int wasteFillThreshold = settingsService.getInt("waste.bin_fill_alert_threshold", 80);

        int createdCount = 0;

        // 1. Missed Cleaning & Overdue Staff Tasks
        for (Task t : taskRepository.findAll()) {
            boolean isOverdue = t.getStatus() == TaskStatus.OVERDUE
                    || ((t.getStatus() == TaskStatus.PENDING || t.getStatus() == TaskStatus.ASSIGNED || t.getStatus() == TaskStatus.IN_PROGRESS)
                    && ((t.getDeadlineAt() != null && t.getDeadlineAt().isBefore(now))
                    || (t.getScheduledStartTime() != null && t.getScheduledStartTime().plusHours(2).isBefore(now))));
            if (!isOverdue) continue;

            boolean cleaning = isCleaningTask(t.getTaskType());
            AlertType type = cleaning ? AlertType.MISSED_CLEANING : AlertType.OVERDUE_TASK;
            AlertSeverity sev = t.getPriority() == TaskPriority.STAT_EMERGENCY ? AlertSeverity.CRITICAL : AlertSeverity.WARNING;
            String code = "ALT-" + (cleaning ? "CLN-" : "TSK-") + t.getTaskCode();
            createdCount += upsertAlert(code, type, sev,
                    (cleaning ? "Missed Cleaning SLA: " : "Overdue Staff Task: ") + t.getTaskCode(),
                    "Task " + t.getTaskCode() + " at " + (t.getLocationName() != null ? t.getLocationName() : "Facility") + " exceeded scheduled deadline.",
                    "TASK", t.getTaskId(), t.getTaskCode(), t.getTargetWard(), t.getTargetRoom());
        }

        // Missed recurring schedules
        for (CleaningSchedule sch : cleaningScheduleRepository.findByActiveTrueAndNextDueAtBeforeOrderByNextDueAtAsc(now)) {
            createdCount += upsertAlert("ALT-SCH-" + sch.getScheduleCode(), AlertType.MISSED_CLEANING, AlertSeverity.WARNING,
                    "Overdue Scheduled Cleaning: " + sch.getScheduleName(),
                    "Recurring schedule " + sch.getScheduleCode() + " was due at " + sch.getNextDueAt() + ".",
                    "CLEANING_SCHEDULE", sch.getScheduleId(), sch.getScheduleCode(), sch.getWard(), sch.getRoom());
        }

        // 2 & 3. Low Inventory & Expiring Inventory
        for (Inventory item : inventoryRepository.findAll()) {
            if (item.getCurrentStock() <= item.getMinimumThreshold()) {
                AlertSeverity sev = item.getCurrentStock() <= 0 || item.getStatus() == InventoryStatus.CRITICAL_DEPLETED
                        ? AlertSeverity.CRITICAL : AlertSeverity.WARNING;
                createdCount += upsertAlert("ALT-LOW-" + item.getItemCode(), AlertType.LOW_INVENTORY, sev,
                        (sev == AlertSeverity.CRITICAL ? "Critical Stock Depletion: " : "Low Stock Alert: ") + item.getItemName(),
                        item.getItemCode() + " stock is " + item.getCurrentStock() + " " + item.getUnitOfMeasure()
                                + " (Minimum: " + item.getMinimumThreshold() + ").",
                        "INVENTORY", item.getItemId(), item.getItemCode(), item.getWard(), null);
            }
            if (item.getExpiryDate() != null && !item.getExpiryDate().isAfter(today.plusDays(expiryWarnDays))) {
                boolean expired = item.getExpiryDate().isBefore(today);
                createdCount += upsertAlert("ALT-EXP-" + item.getItemCode(), AlertType.EXPIRING_INVENTORY,
                        expired ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
                        (expired ? "Expired Stock: " : "Expiring Soon: ") + item.getItemName(),
                        item.getItemCode() + " batch " + (item.getBatchNumber() != null ? item.getBatchNumber() : "")
                                + " expiry date: " + item.getExpiryDate(),
                        "INVENTORY", item.getItemId(), item.getItemCode(), item.getWard(), null);
            }
        }

        // 4. Linen Shortage
        List<Linen> allLinen = linenRepository.findAll();
        if (!allLinen.isEmpty()) {
            long cleanLinen = allLinen.stream().filter(l -> l.getStatus() == LinenStatus.CLEAN).count();
            double cleanPct = (cleanLinen * 100.0) / allLinen.size();
            if (cleanLinen <= 1 || cleanPct < 25.0) {
                createdCount += upsertAlert("ALT-LINEN-POOL-LOW", AlertType.LINEN_SHORTAGE, AlertSeverity.WARNING,
                        "Clean Linen Reserve Shortage",
                        "Only " + cleanLinen + " of " + allLinen.size() + " tracked linen items (" + Math.round(cleanPct) + "%) are clean & ready.",
                        "LINEN", null, "LINEN-POOL", null, null);
            }
        }

        // 5 & 6. Equipment Malfunction & Pending Maintenance
        for (Equipment eq : equipmentRepository.findAll()) {
            if (eq.getStatus() == EquipmentStatus.DAMAGED || eq.getCondition() == EquipmentCondition.CRITICAL) {
                createdCount += upsertAlert("ALT-EQ-MALF-" + eq.getEquipmentCode(), AlertType.EQUIPMENT_MALFUNCTION, AlertSeverity.CRITICAL,
                        "Equipment Malfunction: " + eq.getName(),
                        eq.getEquipmentCode() + " reported damaged or in critical condition at " + eq.getLocationName(),
                        "EQUIPMENT", eq.getEquipmentId(), eq.getEquipmentCode(), eq.getCurrentWard(), eq.getCurrentRoom());
            }
            if (eq.getNextMaintenanceDue() != null && !eq.getNextMaintenanceDue().isAfter(today)) {
                createdCount += upsertAlert("ALT-EQ-DUE-" + eq.getEquipmentCode(), AlertType.PENDING_MAINTENANCE, AlertSeverity.WARNING,
                        "Overdue Preventive Maintenance: " + eq.getEquipmentCode(),
                        eq.getName() + " preventive maintenance due since " + eq.getNextMaintenanceDue(),
                        "EQUIPMENT", eq.getEquipmentId(), eq.getEquipmentCode(), eq.getCurrentWard(), eq.getCurrentRoom());
            }
        }
        for (MaintenanceRequest mr : maintenanceRequestRepository.findAll()) {
            if (mr.getStatus() == MaintenanceRequestStatus.REQUESTED || mr.getStatus() == MaintenanceRequestStatus.ASSIGNED) {
                if (mr.getPriority() == MaintenancePriority.CRITICAL || mr.getPriority() == MaintenancePriority.HIGH) {
                    createdCount += upsertAlert("ALT-MNT-" + mr.getRequestCode(), AlertType.PENDING_MAINTENANCE,
                            mr.getPriority() == MaintenancePriority.CRITICAL ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
                            "Pending High-Priority Maintenance: " + mr.getTitle(),
                            "Work order " + mr.getRequestCode() + " awaits technician repair.",
                            "MAINTENANCE_REQUEST", mr.getRequestId(), mr.getRequestCode(), mr.getWard(), mr.getRoom());
                }
            }
        }

        // 8. Room Readiness Failures
        for (Room room : roomRepository.findAll()) {
            if (room.getReadinessStatus() == ReadinessStatus.DIRTY_PENDING_CLEAN
                    || room.getReadinessStatus() == ReadinessStatus.MAINTENANCE_REQUIRED) {
                createdCount += upsertAlert("ALT-RM-FAIL-" + room.getRoomNumber(), AlertType.ROOM_READINESS_FAILURE,
                        room.getReadinessStatus() == ReadinessStatus.MAINTENANCE_REQUIRED ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
                        "Room Readiness Failure: Room " + room.getRoomNumber(),
                        "Room " + room.getRoomNumber() + " blocked from clinical admission (" + room.getReadinessStatus().name() + ").",
                        "ROOM", room.getRoomId(), room.getQrCodeIdentifier(), room.getWard(), room);
            }
        }

        // 9. Ward Hygiene Deterioration & Near-Full Waste Bins
        for (Ward w : wardRepository.findAll()) {
            double score = w.getCurrentHygieneScore() != null ? w.getCurrentHygieneScore().doubleValue() : 100.0;
            double target = w.getHygieneTargetScore() != null ? w.getHygieneTargetScore().doubleValue() : 90.0;
            if (score < target - 2.0) {
                createdCount += upsertAlert("ALT-WARD-HYG-" + w.getWardCode(), AlertType.HYGIENE_DETERIORATION,
                        score < target - 5.0 ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
                        "Hygiene Deterioration in " + w.getName(),
                        "Current ward score " + score + "% fell below compliance target " + target + "%.",
                        "WARD", w.getWardId() != null ? w.getWardId().longValue() : null, w.getWardCode(), w, null);
            }
        }
        for (WasteBin bin : wasteBinRepository.findAll()) {
            if (bin.getFillPercentage() >= wasteFillThreshold) {
                createdCount += upsertAlert("ALT-WST-" + bin.getBinCode(), AlertType.HYGIENE_DETERIORATION,
                        bin.getFillPercentage() >= 90 ? AlertSeverity.CRITICAL : AlertSeverity.WARNING,
                        "Bio-Waste Bin Threshold Exceeded: " + bin.getBinCode(),
                        bin.getBinName() + " at " + bin.getFillPercentage() + "% capacity requires sealed removal.",
                        "WASTE_BIN", bin.getBinId(), bin.getBinCode(), bin.getWard(), bin.getRoom());
            }
        }

        auditService.logAction("ALERTS_EVALUATED", "ALERT_ENGINE", "SYSTEM",
                "Smart Alert engine evaluated operational rules (" + createdCount + " new alert(s) triggered)");
        Map<String, Object> result = getAlertStats();
        result.put("newlyTriggered", createdCount);
        return result;
    }

    @Transactional
    public Map<String, Object> acknowledgeAlert(Long alertId) {
        Alert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new ResourceNotFoundException("Alert not found: " + alertId));
        User cur = resolveCurrentUser();
        alert.setStatus(AlertStatus.ACKNOWLEDGED);
        alert.setAcknowledgedBy(cur);
        alert.setAcknowledgedByName(cur != null ? cur.getFullName() : "Clinical Operator");
        alert.setAcknowledgedAt(LocalDateTime.now());
        Alert saved = alertRepository.save(alert);

        auditService.logAction("ALERT_ACKNOWLEDGED", "SYSTEM_ALERT", saved.getAlertCode(),
                "Acknowledged alert: " + saved.getTitle());
        return toDto(saved);
    }

    @Transactional
    public Map<String, Object> resolveAlert(Long alertId, String notes) {
        Alert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new ResourceNotFoundException("Alert not found: " + alertId));
        User cur = resolveCurrentUser();
        alert.setStatus(AlertStatus.RESOLVED);
        alert.setResolvedBy(cur);
        alert.setResolvedAt(LocalDateTime.now());
        alert.setResolutionNotes(notes != null && !notes.isBlank() ? notes.trim() : "Resolved after corrective verification");
        Alert saved = alertRepository.save(alert);

        auditService.logAction("ALERT_RESOLVED", "SYSTEM_ALERT", saved.getAlertCode(),
                "Resolved alert: " + saved.getTitle());
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAlertStats() {
        List<Alert> all = alertRepository.findAll();
        long active = all.stream().filter(a -> a.getStatus() == AlertStatus.ACTIVE).count();
        long acknowledged = all.stream().filter(a -> a.getStatus() == AlertStatus.ACKNOWLEDGED).count();
        long resolved = all.stream().filter(a -> a.getStatus() == AlertStatus.RESOLVED).count();
        long criticalActive = all.stream().filter(a -> a.getStatus() != AlertStatus.RESOLVED && a.getSeverity() == AlertSeverity.CRITICAL).count();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalAlerts", all.size());
        stats.put("activeCount", active);
        stats.put("acknowledgedCount", acknowledged);
        stats.put("resolvedCount", resolved);
        stats.put("criticalOpenCount", criticalActive);
        return stats;
    }

    private int upsertAlert(String code, AlertType type, AlertSeverity severity, String title, String message,
                            String resourceType, Long resourceId, String resourceCode, Ward ward, Room room) {
        Optional<Alert> existing = alertRepository.findByAlertCode(code);
        if (existing.isPresent()) {
            Alert a = existing.get();
            if (a.getStatus() == AlertStatus.RESOLVED) {
                a.setStatus(AlertStatus.ACTIVE);
                a.setSeverity(severity);
                a.setTitle(title);
                a.setMessage(message);
                alertRepository.save(a);
                return 1;
            }
            return 0;
        }
        Alert alert = new Alert();
        alert.setAlertCode(code);
        alert.setAlertType(type);
        alert.setSeverity(severity);
        alert.setStatus(AlertStatus.ACTIVE);
        alert.setTitle(title);
        alert.setMessage(message);
        alert.setResourceType(resourceType);
        alert.setResourceId(resourceId);
        alert.setResourceCode(resourceCode);
        alert.setWard(ward);
        alert.setRoom(room);
        alertRepository.save(alert);
        return 1;
    }

    private boolean isCleaningTask(TaskType type) {
        return type == TaskType.TERMINAL_ROOM_CLEAN
                || type == TaskType.ROUTINE_WARD_MOP
                || type == TaskType.UVC_STERILIZATION_CYCLE
                || type == TaskType.BED_DISINFECTION
                || type == TaskType.TOILET_DEEP_CLEAN
                || type == TaskType.CORRIDOR_SANITY_MOP
                || type == TaskType.WAITING_AREA_SANITATION
                || type == TaskType.HANDWASH_STATION_SERVICE;
    }

    private Map<String, Object> toDto(Alert a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("alertId", a.getAlertId());
        m.put("alertCode", a.getAlertCode());
        m.put("alertType", a.getAlertType().name());
        m.put("severity", a.getSeverity().name());
        m.put("status", a.getStatus().name());
        m.put("title", a.getTitle());
        m.put("message", a.getMessage());
        m.put("resourceType", a.getResourceType());
        m.put("resourceId", a.getResourceId());
        m.put("resourceCode", a.getResourceCode());
        m.put("wardId", a.getWard() != null ? a.getWard().getWardId() : null);
        m.put("wardName", a.getWard() != null ? a.getWard().getName() : null);
        m.put("roomId", a.getRoom() != null ? a.getRoom().getRoomId() : null);
        m.put("roomNumber", a.getRoom() != null ? a.getRoom().getRoomNumber() : null);
        m.put("acknowledgedByName", a.getAcknowledgedByName());
        m.put("acknowledgedAt", a.getAcknowledgedAt());
        m.put("resolvedAt", a.getResolvedAt());
        m.put("resolutionNotes", a.getResolutionNotes());
        m.put("createdAt", a.getCreatedAt());
        return m;
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }
}
