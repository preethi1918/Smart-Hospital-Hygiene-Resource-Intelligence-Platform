package com.smarthospital.service;

import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class WardHygieneService {

    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;
    private final TaskRepository taskRepository;
    private final CleaningScheduleRepository scheduleRepository;
    private final LinenRepository linenRepository;
    private final EquipmentRepository equipmentRepository;
    private final WasteBinRepository wasteBinRepository;
    private final WardHygieneLogRepository wardHygieneLogRepository;
    private final AuditService auditService;

    public WardHygieneService(WardRepository wardRepository,
                              RoomRepository roomRepository,
                              TaskRepository taskRepository,
                              CleaningScheduleRepository scheduleRepository,
                              LinenRepository linenRepository,
                              EquipmentRepository equipmentRepository,
                              WasteBinRepository wasteBinRepository,
                              WardHygieneLogRepository wardHygieneLogRepository,
                              AuditService auditService) {
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
        this.taskRepository = taskRepository;
        this.scheduleRepository = scheduleRepository;
        this.linenRepository = linenRepository;
        this.equipmentRepository = equipmentRepository;
        this.wasteBinRepository = wasteBinRepository;
        this.wardHygieneLogRepository = wardHygieneLogRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> computeAllWardHygiene() {
        return wardRepository.findAll().stream()
                .map(w -> computeWardMetrics(w, false))
                .sorted(Comparator.comparing(m -> ((Number) m.get("hygieneScore")).doubleValue()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWardHygieneDetail(Integer wardId) {
        Ward w = wardRepository.findById(wardId)
                .orElseThrow(() -> new ResourceNotFoundException("Ward not found: " + wardId));
        Map<String, Object> metrics = computeWardMetrics(w, false);
        List<Map<String, Object>> trends = wardHygieneLogRepository.findByWard_WardIdOrderByRecordedAtDesc(wardId).stream()
                .limit(30)
                .map(l -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("hygieneScore", l.getHygieneScore());
                    row.put("cleaningCompletionRate", l.getCleaningCompletionRate());
                    row.put("pendingCleaningTasks", l.getPendingCleaningTasks());
                    row.put("hygieneViolations", l.getHygieneViolations());
                    row.put("recordedAt", l.getRecordedAt());
                    return row;
                }).collect(Collectors.toList());
        metrics.put("historicalTrend", trends);
        return metrics;
    }

    @Transactional
    public List<Map<String, Object>> recordAllWardSnapshots() {
        List<Map<String, Object>> results = new ArrayList<>();
        for (Ward w : wardRepository.findAll()) {
            results.add(computeWardMetrics(w, true));
        }
        auditService.logAction("WARD_HYGIENE_SNAPSHOT", "WARD_HYGIENE", "ALL_WARDS",
                "Computed and persisted hygiene intelligence snapshot across " + results.size() + " wards");
        return results;
    }

    private Map<String, Object> computeWardMetrics(Ward ward, boolean persist) {
        Integer wardId = ward.getWardId();
        LocalDateTime now = LocalDateTime.now();

        List<Room> rooms = roomRepository.findAll().stream()
                .filter(r -> r.getWard() != null && r.getWard().getWardId().equals(wardId))
                .collect(Collectors.toList());
        long readyRooms = rooms.stream().filter(r -> r.getReadinessStatus() == ReadinessStatus.READY_FOR_USE
                || r.getReadinessStatus() == ReadinessStatus.OCCUPIED).count();
        double roomReadyRate = rooms.isEmpty() ? 100.0 : (readyRooms * 100.0) / rooms.size();

        List<Task> tasks = taskRepository.findByTargetWard_WardId(wardId);
        long completedTasks = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.VERIFIED).count();
        long pendingTasks = tasks.stream().filter(t -> t.getStatus() == TaskStatus.PENDING
                || t.getStatus() == TaskStatus.ASSIGNED || t.getStatus() == TaskStatus.IN_PROGRESS).count();
        long overdueTasks = tasks.stream().filter(t -> t.getStatus() == TaskStatus.OVERDUE
                || ((t.getStatus() == TaskStatus.PENDING || t.getStatus() == TaskStatus.ASSIGNED)
                && t.getDeadlineAt() != null && t.getDeadlineAt().isBefore(now))).count();

        double cleaningCompletionRate = tasks.isEmpty()
                ? (ward.getCurrentHygieneScore() != null ? ward.getCurrentHygieneScore().doubleValue() : 92.0)
                : (completedTasks * 100.0) / tasks.size();

        long overdueSchedules = scheduleRepository.findByWard_WardIdAndActiveTrueOrderByNextDueAtAsc(wardId).stream()
                .filter(s -> s.getNextDueAt() != null && s.getNextDueAt().isBefore(now)).count();

        List<Linen> linen = linenRepository.findAll().stream()
                .filter(l -> l.getAssignedWard() != null && l.getAssignedWard().getWardId().equals(wardId))
                .collect(Collectors.toList());
        long cleanOrActiveLinen = linen.stream().filter(l -> l.getStatus() == LinenStatus.CLEAN || l.getStatus() == LinenStatus.IN_USE).count();
        double linenRate = linen.isEmpty() ? 94.0 : (cleanOrActiveLinen * 100.0) / linen.size();

        List<Equipment> equip = equipmentRepository.findAll().stream()
                .filter(e -> e.getCurrentWard() != null && e.getCurrentWard().getWardId().equals(wardId))
                .collect(Collectors.toList());
        long readyEquip = equip.stream().filter(e -> e.getStatus() == EquipmentStatus.AVAILABLE || e.getStatus() == EquipmentStatus.IN_USE).count();
        double equipRate = equip.isEmpty() ? 96.0 : (readyEquip * 100.0) / equip.size();

        long dirtyRooms = rooms.stream().filter(r -> r.getReadinessStatus() == ReadinessStatus.DIRTY_PENDING_CLEAN).count();
        long binViolations = wasteBinRepository.findByWard_WardId(wardId).stream().filter(b -> b.getFillPercentage() >= 85).count();
        int violations = (int) (overdueTasks + overdueSchedules + dirtyRooms + binViolations);

        double rawScore = 0.35 * cleaningCompletionRate + 0.25 * roomReadyRate + 0.20 * linenRate + 0.20 * equipRate - (violations * 3.5);
        double clampedScore = Math.round(Math.max(40.0, Math.min(100.0, rawScore)) * 100.0) / 100.0;

        if (persist) {
            ward.setCurrentHygieneScore(BigDecimal.valueOf(clampedScore));
            wardRepository.save(ward);

            WardHygieneLog log = new WardHygieneLog();
            log.setWard(ward);
            log.setHygieneScore(BigDecimal.valueOf(clampedScore));
            log.setCleaningCompletionRate(BigDecimal.valueOf(Math.round(cleaningCompletionRate * 100.0) / 100.0));
            log.setPendingCleaningTasks((int) (pendingTasks + overdueTasks));
            log.setHygieneViolations(violations);
            log.setLinenAvailabilityRate(BigDecimal.valueOf(Math.round(linenRate * 100.0) / 100.0));
            log.setEquipmentReadinessRate(BigDecimal.valueOf(Math.round(equipRate * 100.0) / 100.0));
            log.setReadyRoomsCount((int) readyRooms);
            log.setTotalRoomsCount(rooms.size());
            log.setRecordedAt(now);
            wardHygieneLogRepository.save(log);
        }

        double target = ward.getHygieneTargetScore() != null ? ward.getHygieneTargetScore().doubleValue() : 90.0;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("wardId", wardId);
        m.put("wardCode", ward.getWardCode());
        m.put("wardName", ward.getName());
        m.put("wardType", ward.getWardType().name());
        m.put("hygieneScore", clampedScore);
        m.put("hygieneTargetScore", target);
        m.put("meetsTarget", clampedScore >= target);
        m.put("cleaningCompletionRate", Math.round(cleaningCompletionRate * 10.0) / 10.0);
        m.put("pendingCleaningTasks", pendingTasks + overdueTasks);
        m.put("hygieneViolations", violations);
        m.put("linenAvailabilityRate", Math.round(linenRate * 10.0) / 10.0);
        m.put("equipmentReadinessRate", Math.round(equipRate * 10.0) / 10.0);
        m.put("readyRoomsCount", readyRooms);
        m.put("totalRoomsCount", rooms.size());
        return m;
    }
}
