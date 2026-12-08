package com.smarthospital.service;

import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final LinenRepository linenRepository;
    private final EquipmentRepository equipmentRepository;
    private final TaskRepository taskRepository;
    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final InventoryRepository inventoryRepository;
    private final WasteLogRepository wasteLogRepository;
    private final WasteBinRepository wasteBinRepository;
    private final AlertRepository alertRepository;
    private final WardHygieneService wardHygieneService;

    public DashboardService(WardRepository wardRepository,
                            RoomRepository roomRepository,
                            BedRepository bedRepository,
                            LinenRepository linenRepository,
                            EquipmentRepository equipmentRepository,
                            TaskRepository taskRepository,
                            MaintenanceRequestRepository maintenanceRequestRepository,
                            InventoryRepository inventoryRepository,
                            WasteLogRepository wasteLogRepository,
                            WasteBinRepository wasteBinRepository,
                            AlertRepository alertRepository,
                            WardHygieneService wardHygieneService) {
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.linenRepository = linenRepository;
        this.equipmentRepository = equipmentRepository;
        this.taskRepository = taskRepository;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.inventoryRepository = inventoryRepository;
        this.wasteLogRepository = wasteLogRepository;
        this.wasteBinRepository = wasteBinRepository;
        this.alertRepository = alertRepository;
        this.wardHygieneService = wardHygieneService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardSummary(Integer wardId, LocalDate startDate, LocalDate endDate) {
        LocalDateTime startDt = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDt = endDate != null ? endDate.plusDays(1).atStartOfDay() : null;

        List<Ward> wards = wardRepository.findAll().stream()
                .filter(w -> wardId == null || w.getWardId().equals(wardId))
                .collect(Collectors.toList());

        List<Room> rooms = roomRepository.findAll().stream()
                .filter(r -> wardId == null || (r.getWard() != null && r.getWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());

        List<Bed> beds = bedRepository.findAll().stream()
                .filter(b -> wardId == null || (b.getRoom() != null && b.getRoom().getWard() != null && b.getRoom().getWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());

        long occupiedRooms = rooms.stream().filter(r -> r.getReadinessStatus() == ReadinessStatus.OCCUPIED).count();
        long readyRooms = rooms.stream().filter(r -> r.getReadinessStatus() == ReadinessStatus.READY_FOR_USE).count();
        long availableRooms = readyRooms;

        List<Task> tasks = taskRepository.findAll().stream()
                .filter(t -> wardId == null || (t.getTargetWard() != null && t.getTargetWard().getWardId().equals(wardId)))
                .filter(t -> inDateRange(t.getScheduledStartTime(), startDt, endDt))
                .collect(Collectors.toList());

        long pendingCleaningTasks = tasks.stream().filter(t -> t.getStatus() == TaskStatus.PENDING
                || t.getStatus() == TaskStatus.ASSIGNED || t.getStatus() == TaskStatus.IN_PROGRESS
                || t.getStatus() == TaskStatus.OVERDUE).count();
        long completedTasks = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED
                || t.getStatus() == TaskStatus.VERIFIED).count();
        double taskCompletionRate = tasks.isEmpty() ? 100.0 : Math.round((completedTasks * 1000.0) / tasks.size()) / 10.0;

        List<Linen> linen = linenRepository.findAll().stream()
                .filter(l -> wardId == null || (l.getAssignedWard() != null && l.getAssignedWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());
        long cleanLinen = linen.stream().filter(l -> l.getStatus() == LinenStatus.CLEAN).count();
        long inUseLinen = linen.stream().filter(l -> l.getStatus() == LinenStatus.IN_USE).count();
        long inLaundryLinen = linen.stream().filter(l -> l.getStatus() == LinenStatus.IN_LAUNDRY).count();
        double linenAvailabilityPct = linen.isEmpty() ? 100.0
                : Math.round(((cleanLinen + inUseLinen) * 1000.0) / linen.size()) / 10.0;

        List<Equipment> equip = equipmentRepository.findAll().stream()
                .filter(e -> wardId == null || (e.getCurrentWard() != null && e.getCurrentWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());
        long availableEquip = equip.stream().filter(e -> e.getStatus() == EquipmentStatus.AVAILABLE || e.getStatus() == EquipmentStatus.IN_USE).count();
        double equipAvailabilityPct = equip.isEmpty() ? 100.0 : Math.round((availableEquip * 1000.0) / equip.size()) / 10.0;

        List<MaintenanceRequest> maintReqs = maintenanceRequestRepository.findAll().stream()
                .filter(m -> wardId == null || (m.getWard() != null && m.getWard().getWardId().equals(wardId)))
                .filter(m -> inDateRange(m.getCreatedAt(), startDt, endDt))
                .collect(Collectors.toList());
        long openMaintReqs = maintReqs.stream().filter(m -> m.getStatus() != MaintenanceRequestStatus.COMPLETED
                && m.getStatus() != MaintenanceRequestStatus.VERIFIED
                && m.getStatus() != MaintenanceRequestStatus.CANCELLED).count();

        List<Inventory> inv = inventoryRepository.findAll().stream()
                .filter(i -> wardId == null || (i.getWard() != null && i.getWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());
        long lowStockInv = inv.stream().filter(i -> i.getCurrentStock() <= i.getMinimumThreshold()).count();
        int totalInventoryUnits = inv.stream().mapToInt(i -> i.getCurrentStock() != null ? i.getCurrentStock() : 0).sum();

        List<WasteLog> wasteLogs = wasteLogRepository.findAll().stream()
                .filter(w -> wardId == null || (w.getWard() != null && w.getWard().getWardId().equals(wardId)))
                .filter(w -> inDateRange(w.getCollectedAt(), startDt, endDt))
                .collect(Collectors.toList());
        double totalWasteKg = wasteLogs.stream().mapToDouble(w -> w.getWeightKg() != null ? w.getWeightKg().doubleValue() : 0.0).sum();

        List<Map<String, Object>> wardBreakdown = wardHygieneService.computeAllWardHygiene().stream()
                .filter(w -> wardId == null || Objects.equals(w.get("wardId"), wardId))
                .collect(Collectors.toList());
        double overallHygiene = wardBreakdown.isEmpty() ? 92.0
                : Math.round(wardBreakdown.stream().mapToDouble(w -> ((Number) w.get("hygieneScore")).doubleValue()).average().orElse(92.0) * 10.0) / 10.0;

        long activeAlerts = alertRepository.findAll().stream()
                .filter(a -> a.getStatus() != AlertStatus.RESOLVED)
                .filter(a -> wardId == null || (a.getWard() != null && a.getWard().getWardId().equals(wardId)))
                .count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalWards", wards.size());
        summary.put("totalRooms", rooms.size());
        summary.put("occupiedRooms", occupiedRooms);
        summary.put("availableRooms", availableRooms);
        summary.put("readyRooms", readyRooms);
        summary.put("totalBeds", beds.size());
        summary.put("occupiedBeds", beds.stream().filter(b -> b.getOperationalStatus() == OperationalStatus.OCCUPIED).count());
        summary.put("pendingCleaningTasks", pendingCleaningTasks);
        summary.put("completedTasksCount", completedTasks);
        summary.put("totalTasksCount", tasks.size());
        summary.put("staffTaskCompletionRate", taskCompletionRate);
        summary.put("linenTotal", linen.size());
        summary.put("linenCleanCount", cleanLinen);
        summary.put("linenInUseCount", inUseLinen);
        summary.put("linenInLaundryCount", inLaundryLinen);
        summary.put("linenAvailabilityPct", linenAvailabilityPct);
        summary.put("equipmentTotal", equip.size());
        summary.put("equipmentAvailableCount", availableEquip);
        summary.put("equipmentAvailabilityPct", equipAvailabilityPct);
        summary.put("maintenanceRequestsTotal", maintReqs.size());
        summary.put("openMaintenanceRequests", openMaintReqs);
        summary.put("inventorySkuCount", inv.size());
        summary.put("inventoryTotalUnits", totalInventoryUnits);
        summary.put("inventoryLowStockCount", lowStockInv);
        summary.put("wasteRecordsCount", wasteLogs.size());
        summary.put("wasteTotalKg", Math.round(totalWasteKg * 100.0) / 100.0);
        summary.put("wasteBinsCount", wasteBinRepository.count());
        summary.put("overallHygieneScore", overallHygiene);
        summary.put("activeAlertsCount", activeAlerts);
        summary.put("wardHygieneBreakdown", wardBreakdown);
        summary.put("generatedAt", LocalDateTime.now());
        return summary;
    }

    private boolean inDateRange(LocalDateTime dt, LocalDateTime start, LocalDateTime end) {
        if (start == null && end == null) return true;
        if (dt == null) return false;
        if (start != null && dt.isBefore(start)) return false;
        if (end != null && !dt.isBefore(end)) return false;
        return true;
    }
}
