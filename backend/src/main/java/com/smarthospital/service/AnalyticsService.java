package com.smarthospital.service;

import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {

    private final TaskRepository taskRepository;
    private final CleaningLogRepository cleaningLogRepository;
    private final CleaningChecklistRepository checklistRepository;
    private final WardHygieneLogRepository wardHygieneLogRepository;
    private final LinenRepository linenRepository;
    private final EquipmentRepository equipmentRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final WasteLogRepository wasteLogRepository;
    private final UserRepository userRepository;
    private final WardHygieneService wardHygieneService;

    public AnalyticsService(TaskRepository taskRepository,
                            CleaningLogRepository cleaningLogRepository,
                            CleaningChecklistRepository checklistRepository,
                            WardHygieneLogRepository wardHygieneLogRepository,
                            LinenRepository linenRepository,
                            EquipmentRepository equipmentRepository,
                            InventoryRepository inventoryRepository,
                            InventoryTransactionRepository transactionRepository,
                            MaintenanceRequestRepository maintenanceRequestRepository,
                            MaintenanceLogRepository maintenanceLogRepository,
                            WasteLogRepository wasteLogRepository,
                            UserRepository userRepository,
                            WardHygieneService wardHygieneService) {
        this.taskRepository = taskRepository;
        this.cleaningLogRepository = cleaningLogRepository;
        this.checklistRepository = checklistRepository;
        this.wardHygieneLogRepository = wardHygieneLogRepository;
        this.linenRepository = linenRepository;
        this.equipmentRepository = equipmentRepository;
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.maintenanceLogRepository = maintenanceLogRepository;
        this.wasteLogRepository = wasteLogRepository;
        this.userRepository = userRepository;
        this.wardHygieneService = wardHygieneService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOverview(Integer wardId, LocalDate startDate, LocalDate endDate) {
        LocalDate effectiveStart = startDate != null ? startDate : LocalDate.now().minusDays(30);
        LocalDate effectiveEnd = endDate != null ? endDate : LocalDate.now();
        LocalDateTime startDt = effectiveStart.atStartOfDay();
        LocalDateTime endDt = effectiveEnd.plusDays(1).atStartOfDay();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("startDate", effectiveStart);
        out.put("endDate", effectiveEnd);
        out.put("wardId", wardId);
        out.put("cleaningPerformance", buildCleaningPerformance(wardId, startDt, endDt));
        out.put("wardHygiene", buildWardHygieneAnalytics(wardId, startDt, endDt));
        out.put("linenUsage", buildLinenUsage(wardId));
        out.put("equipmentUtilization", buildEquipmentUtilization(wardId));
        out.put("inventoryConsumption", buildInventoryConsumption(wardId, startDt, endDt));
        out.put("maintenanceAnalytics", buildMaintenanceAnalytics(wardId, startDt, endDt));
        out.put("wasteGeneration", buildWasteAnalytics(wardId, startDt, endDt));
        out.put("staffProductivity", buildStaffProductivity(startDt, endDt));
        return out;
    }

    private Map<String, Object> buildCleaningPerformance(Integer wardId, LocalDateTime startDt, LocalDateTime endDt) {
        List<Task> tasks = taskRepository.findAll().stream()
                .filter(t -> wardId == null || (t.getTargetWard() != null && t.getTargetWard().getWardId().equals(wardId)))
                .filter(t -> inRange(t.getScheduledStartTime(), startDt, endDt))
                .collect(Collectors.toList());

        long completed = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.VERIFIED).count();
        long overdue = tasks.stream().filter(t -> t.getStatus() == TaskStatus.OVERDUE).count();

        List<CleaningLog> logs = cleaningLogRepository.findAll().stream()
                .filter(l -> wardId == null || (l.getRoom() != null && l.getRoom().getWard() != null && l.getRoom().getWard().getWardId().equals(wardId)))
                .filter(l -> inRange(l.getCompletedAt(), startDt, endDt))
                .collect(Collectors.toList());

        Map<String, Long> byMethod = logs.stream().collect(Collectors.groupingBy(
                l -> l.getCleaningMethod() != null ? l.getCleaningMethod().name() : "UNKNOWN", Collectors.counting()));
        double avgScore = logs.stream().filter(l -> l.getHygieneScorePostClean() != null)
                .mapToDouble(l -> l.getHygieneScorePostClean().doubleValue()).average().orElse(96.5);
        double avgMinutes = logs.stream()
                .filter(l -> l.getStartedAt() != null && l.getCompletedAt() != null)
                .mapToLong(l -> Math.max(5L, Duration.between(l.getStartedAt(), l.getCompletedAt()).toMinutes()))
                .average().orElse(28.0);

        List<CleaningChecklist> chks = checklistRepository.findAll();
        long chkPassed = chks.stream().filter(c -> Boolean.TRUE.equals(c.getAllRequiredPassed())).count();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalTasks", tasks.size());
        m.put("completedTasks", completed);
        m.put("overdueTasks", overdue);
        m.put("completionRate", tasks.isEmpty() ? 100.0 : Math.round((completed * 1000.0) / tasks.size()) / 10.0);
        m.put("avgPostCleanScore", Math.round(avgScore * 10.0) / 10.0);
        m.put("avgTurnaroundMinutes", Math.round(avgMinutes * 10.0) / 10.0);
        m.put("checklistPassRate", chks.isEmpty() ? 100.0 : Math.round((chkPassed * 1000.0) / chks.size()) / 10.0);
        m.put("byMethod", byMethod);
        return m;
    }

    private Map<String, Object> buildWardHygieneAnalytics(Integer wardId, LocalDateTime startDt, LocalDateTime endDt) {
        List<Map<String, Object>> wards = wardHygieneService.computeAllWardHygiene().stream()
                .filter(w -> wardId == null || Objects.equals(w.get("wardId"), wardId))
                .collect(Collectors.toList());

        List<WardHygieneLog> logs = wardHygieneLogRepository.findAll().stream()
                .filter(l -> wardId == null || (l.getWard() != null && l.getWard().getWardId().equals(wardId)))
                .filter(l -> inRange(l.getRecordedAt(), startDt, endDt))
                .collect(Collectors.toList());

        Map<String, List<WardHygieneLog>> byDay = logs.stream()
                .collect(Collectors.groupingBy(l -> l.getRecordedAt().toLocalDate().toString()));
        List<Map<String, Object>> dailyTrend = byDay.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> {
                    double avg = e.getValue().stream().mapToDouble(x -> x.getHygieneScore().doubleValue()).average().orElse(90.0);
                    return Map.<String, Object>of("date", e.getKey(), "avgHygieneScore", Math.round(avg * 100.0) / 100.0);
                }).collect(Collectors.toList());

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("wardComparison", wards);
        m.put("dailyTrend", dailyTrend);
        return m;
    }

    private Map<String, Object> buildLinenUsage(Integer wardId) {
        List<Linen> linen = linenRepository.findAll().stream()
                .filter(l -> wardId == null || (l.getAssignedWard() != null && l.getAssignedWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());
        Map<String, Long> byStatus = linen.stream().collect(Collectors.groupingBy(l -> l.getStatus().name(), Collectors.counting()));
        Map<String, Long> byType = linen.stream().collect(Collectors.groupingBy(l -> l.getLinenType().name(), Collectors.counting()));
        double avgWash = linen.stream().mapToInt(l -> l.getWashCycleCount() != null ? l.getWashCycleCount() : 0).average().orElse(0.0);
        long damaged = linen.stream().filter(l -> l.getStatus() == LinenStatus.DAMAGED || l.getStatus() == LinenStatus.RETIRED).count();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalAssets", linen.size());
        m.put("byStatus", byStatus);
        m.put("byType", byType);
        m.put("avgWashCycles", Math.round(avgWash * 10.0) / 10.0);
        m.put("damagedOrRetiredCount", damaged);
        return m;
    }

    private Map<String, Object> buildEquipmentUtilization(Integer wardId) {
        List<Equipment> equip = equipmentRepository.findAll().stream()
                .filter(e -> wardId == null || (e.getCurrentWard() != null && e.getCurrentWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());
        Map<String, Long> byCategory = equip.stream().collect(Collectors.groupingBy(e -> e.getCategory().name(), Collectors.counting()));
        Map<String, Long> byStatus = equip.stream().collect(Collectors.groupingBy(e -> e.getStatus().name(), Collectors.counting()));
        long inUse = equip.stream().filter(e -> e.getStatus() == EquipmentStatus.IN_USE).count();
        long operational = equip.stream().filter(e -> e.getStatus() == EquipmentStatus.AVAILABLE || e.getStatus() == EquipmentStatus.IN_USE).count();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalEquipment", equip.size());
        m.put("utilizationRate", operational == 0 ? 0.0 : Math.round((inUse * 1000.0) / operational) / 10.0);
        m.put("operationalAvailabilityRate", equip.isEmpty() ? 100.0 : Math.round((operational * 1000.0) / equip.size()) / 10.0);
        m.put("byCategory", byCategory);
        m.put("byStatus", byStatus);
        return m;
    }

    private Map<String, Object> buildInventoryConsumption(Integer wardId, LocalDateTime startDt, LocalDateTime endDt) {
        List<Inventory> items = inventoryRepository.findAll().stream()
                .filter(i -> wardId == null || (i.getWard() != null && i.getWard().getWardId().equals(wardId)))
                .collect(Collectors.toList());
        List<InventoryTransaction> txs = transactionRepository.findAll().stream()
                .filter(tx -> wardId == null || (tx.getWard() != null && tx.getWard().getWardId().equals(wardId)))
                .filter(tx -> inRange(tx.getTransactionAt(), startDt, endDt))
                .collect(Collectors.toList());

        int stockInQty = txs.stream().filter(t -> t.getQuantityChange() > 0).mapToInt(InventoryTransaction::getQuantityChange).sum();
        int stockOutQty = txs.stream().filter(t -> t.getQuantityChange() < 0).mapToInt(t -> Math.abs(t.getQuantityChange())).sum();

        Map<String, Long> byStatus = items.stream().collect(Collectors.groupingBy(i -> i.getStatus().name(), Collectors.counting()));
        Map<String, Integer> stockByCategory = items.stream().collect(Collectors.groupingBy(
                i -> i.getCategory().name(), Collectors.summingInt(i -> i.getCurrentStock() != null ? i.getCurrentStock() : 0)));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalSkus", items.size());
        m.put("stockInUnitsPeriod", stockInQty);
        m.put("stockOutUnitsPeriod", stockOutQty);
        m.put("transactionCountPeriod", txs.size());
        m.put("byStatus", byStatus);
        m.put("stockByCategory", stockByCategory);
        return m;
    }

    private Map<String, Object> buildMaintenanceAnalytics(Integer wardId, LocalDateTime startDt, LocalDateTime endDt) {
        List<MaintenanceRequest> reqs = maintenanceRequestRepository.findAll().stream()
                .filter(r -> wardId == null || (r.getWard() != null && r.getWard().getWardId().equals(wardId)))
                .filter(r -> inRange(r.getCreatedAt(), startDt, endDt))
                .collect(Collectors.toList());
        long totalDowntime = reqs.stream().mapToLong(r -> r.getDowntimeMinutes() != null ? r.getDowntimeMinutes() : 0L).sum();
        Map<String, Long> byType = reqs.stream().collect(Collectors.groupingBy(r -> r.getMaintenanceType().name(), Collectors.counting()));
        Map<String, Long> byPriority = reqs.stream().collect(Collectors.groupingBy(r -> r.getPriority().name(), Collectors.counting()));
        double totalCost = maintenanceLogRepository.findAll().stream()
                .filter(l -> inRange(l.getPerformedAt(), startDt, endDt))
                .mapToDouble(l -> l.getCost() != null ? l.getCost().doubleValue() : 0.0).sum();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalRequests", reqs.size());
        m.put("totalDowntimeMinutes", totalDowntime);
        m.put("totalMaintenanceCost", Math.round(totalCost * 100.0) / 100.0);
        m.put("byType", byType);
        m.put("byPriority", byPriority);
        return m;
    }

    private Map<String, Object> buildWasteAnalytics(Integer wardId, LocalDateTime startDt, LocalDateTime endDt) {
        List<WasteLog> logs = wasteLogRepository.findAll().stream()
                .filter(w -> wardId == null || (w.getWard() != null && w.getWard().getWardId().equals(wardId)))
                .filter(w -> inRange(w.getCollectedAt(), startDt, endDt))
                .collect(Collectors.toList());
        Map<String, Double> kgByCategory = new LinkedHashMap<>();
        for (WasteCategory c : WasteCategory.values()) {
            double kg = logs.stream().filter(l -> l.getWasteCategory() == c && l.getWeightKg() != null)
                    .mapToDouble(l -> l.getWeightKg().doubleValue()).sum();
            kgByCategory.put(c.name(), Math.round(kg * 100.0) / 100.0);
        }
        double totalKg = logs.stream().mapToDouble(w -> w.getWeightKg() != null ? w.getWeightKg().doubleValue() : 0.0).sum();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalManifests", logs.size());
        m.put("totalWeightKg", Math.round(totalKg * 100.0) / 100.0);
        m.put("kgByCategory", kgByCategory);
        return m;
    }

    private Map<String, Object> buildStaffProductivity(LocalDateTime startDt, LocalDateTime endDt) {
        List<Task> tasks = taskRepository.findAll().stream()
                .filter(t -> inRange(t.getScheduledStartTime(), startDt, endDt))
                .collect(Collectors.toList());
        List<User> staff = userRepository.findAll();

        List<Map<String, Object>> leaderboard = new ArrayList<>();
        for (User u : staff) {
            List<Task> userTasks = tasks.stream()
                    .filter(t -> t.getAssignedTo() != null && t.getAssignedTo().getUserId().equals(u.getUserId()))
                    .collect(Collectors.toList());
            long done = userTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.VERIFIED).count();
            long active = userTasks.stream().filter(t -> t.getStatus() == TaskStatus.PENDING || t.getStatus() == TaskStatus.ASSIGNED || t.getStatus() == TaskStatus.IN_PROGRESS).count();
            leaderboard.add(Map.of(
                    "staffName", u.getFullName(),
                    "roleCode", u.getRole().getRoleCode().name(),
                    "completedTasks", done,
                    "activeTasks", active
            ));
        }

        long completedTotal = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.VERIFIED).count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalStaff", staff.size());
        m.put("tasksEvaluated", tasks.size());
        m.put("completedTasks", completedTotal);
        m.put("overallCompletionRate", tasks.isEmpty() ? 100.0 : Math.round((completedTotal * 1000.0) / tasks.size()) / 10.0);
        m.put("staffLeaderboard", leaderboard);
        return m;
    }

    private boolean inRange(LocalDateTime dt, LocalDateTime start, LocalDateTime end) {
        if (dt == null) return false;
        return !dt.isBefore(start) && dt.isBefore(end);
    }
}
