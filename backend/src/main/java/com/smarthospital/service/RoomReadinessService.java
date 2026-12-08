package com.smarthospital.service;

import com.smarthospital.exception.BadRequestException;
import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import com.smarthospital.security.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class RoomReadinessService {

    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final TaskRepository taskRepository;
    private final CleaningChecklistRepository checklistRepository;
    private final LinenRepository linenRepository;
    private final EquipmentRepository equipmentRepository;
    private final WasteBinRepository wasteBinRepository;
    private final WasteLogRepository wasteLogRepository;
    private final RoomReadinessLogRepository readinessLogRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public RoomReadinessService(RoomRepository roomRepository,
                                BedRepository bedRepository,
                                TaskRepository taskRepository,
                                CleaningChecklistRepository checklistRepository,
                                LinenRepository linenRepository,
                                EquipmentRepository equipmentRepository,
                                WasteBinRepository wasteBinRepository,
                                WasteLogRepository wasteLogRepository,
                                RoomReadinessLogRepository readinessLogRepository,
                                UserRepository userRepository,
                                AuditService auditService) {
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.taskRepository = taskRepository;
        this.checklistRepository = checklistRepository;
        this.linenRepository = linenRepository;
        this.equipmentRepository = equipmentRepository;
        this.wasteBinRepository = wasteBinRepository;
        this.wasteLogRepository = wasteLogRepository;
        this.readinessLogRepository = readinessLogRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> evaluateAllRooms(Integer wardId) {
        return roomRepository.findAll().stream()
                .filter(r -> wardId == null || (r.getWard() != null && r.getWard().getWardId().equals(wardId)))
                .map(r -> evaluateRoomInternal(r, false))
                .collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> evaluateRoomById(Long roomId, boolean persistLog) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + roomId));
        return evaluateRoomInternal(room, persistLog);
    }

    /**
     * Checks whether active operational blockers exist before transitioning a room to READY_FOR_USE
     * from RoomService/structure updates. Throws BadRequestException if hygiene or resource blockers are present.
     */
    @Transactional(readOnly = true)
    public void assertCanMarkReady(Room room) {
        List<String> blockers = collectActiveBlockers(room, false);
        if (!blockers.isEmpty()) {
            throw new BadRequestException("Room '" + room.getRoomNumber()
                    + "' cannot be marked READY_FOR_USE while checks remain incomplete: "
                    + String.join("; ", blockers));
        }
    }

    /**
     * Strict room readiness gate: requires cleaning completion (room not DIRTY_PENDING_CLEAN/MAINTENANCE_REQUIRED),
     * hygiene verification, clean linen availability, functional equipment, and cleared waste bins.
     */
    @Transactional
    public Map<String, Object> markRoomReady(Long roomId) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + roomId));

        List<String> blockers = collectActiveBlockers(room, true);
        if (!blockers.isEmpty()) {
            saveReadinessLog(room, false, blockers);
            throw new BadRequestException("Readiness verification failed for room '" + room.getRoomNumber()
                    + "': " + String.join("; ", blockers));
        }

        ReadinessStatus prev = room.getReadinessStatus();
        room.setReadinessStatus(ReadinessStatus.READY_FOR_USE);
        if (room.getLastCleanedAt() == null) {
            room.setLastCleanedAt(LocalDateTime.now());
        }
        roomRepository.save(room);

        Map<String, Object> evaluation = evaluateRoomInternal(room, true);
        auditService.logStateChange("ROOM_CERTIFIED_READY", "ROOM", room.getRoomNumber(),
                prev != null ? Map.of("readinessStatus", prev.name()) : null,
                Map.of("readinessStatus", ReadinessStatus.READY_FOR_USE.name(), "score", evaluation.get("readinessScore")),
                "Certified Room " + room.getRoomNumber() + " READY_FOR_USE (Score: " + evaluation.get("readinessScore") + "%)");
        return evaluation;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getReadinessHistory(Long roomId) {
        List<RoomReadinessLog> logs = roomId != null
                ? readinessLogRepository.findByRoom_RoomIdOrderByEvaluatedAtDesc(roomId)
                : readinessLogRepository.findTop100ByOrderByEvaluatedAtDesc();
        return logs.stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("readinessLogId", l.getReadinessLogId());
            m.put("roomId", l.getRoom().getRoomId());
            m.put("roomNumber", l.getRoom().getRoomNumber());
            m.put("wardName", l.getWard() != null ? l.getWard().getName() : null);
            m.put("readinessStatus", l.getReadinessStatus().name());
            m.put("readinessScore", l.getReadinessScore());
            m.put("cleaningComplete", l.getCleaningComplete());
            m.put("hygienePassed", l.getHygienePassed());
            m.put("linenReady", l.getLinenReady());
            m.put("equipmentReady", l.getEquipmentReady());
            m.put("wasteCleared", l.getWasteCleared());
            m.put("missingRequirements", l.getMissingRequirements());
            m.put("evaluatedByName", l.getEvaluatedByName());
            m.put("evaluatedAt", l.getEvaluatedAt());
            return m;
        }).collect(Collectors.toList());
    }

    private Map<String, Object> evaluateRoomInternal(Room room, boolean persistLog) {
        Long roomId = room.getRoomId();
        Integer wardId = room.getWard() != null ? room.getWard().getWardId() : null;

        List<Task> roomTasks = taskRepository.findByTargetRoom_RoomId(roomId);
        List<Task> openCleaningTasks = roomTasks.stream()
                .filter(t -> t.getStatus() == TaskStatus.PENDING || t.getStatus() == TaskStatus.ASSIGNED
                        || t.getStatus() == TaskStatus.IN_PROGRESS || t.getStatus() == TaskStatus.OVERDUE)
                .collect(Collectors.toList());

        List<CleaningChecklist> roomChecklists = checklistRepository.findByRoom_RoomIdOrderByCreatedAtDesc(roomId);
        boolean checklistFailed = !roomChecklists.isEmpty() && Boolean.FALSE.equals(roomChecklists.get(0).getAllRequiredPassed());

        List<Bed> beds = bedRepository.findByRoom_RoomId(roomId);
        boolean dirtyOrBrokenBed = beds.stream().anyMatch(b -> b.getOperationalStatus() == OperationalStatus.DIRTY_PENDING_STRIP
                || b.getOperationalStatus() == OperationalStatus.MAINTENANCE_OUT_OF_SERVICE);

        List<Linen> wardLinen = wardId != null ? linenRepository.findAll().stream()
                .filter(l -> l.getAssignedWard() != null && l.getAssignedWard().getWardId().equals(wardId))
                .collect(Collectors.toList()) : List.of();
        boolean damagedOrDueLinen = beds.stream().anyMatch(b -> b.getOperationalStatus() == OperationalStatus.DIRTY_PENDING_STRIP)
                || (!wardLinen.isEmpty() && wardLinen.stream().noneMatch(l -> l.getStatus() == LinenStatus.CLEAN || l.getStatus() == LinenStatus.IN_USE));

        List<Equipment> roomEquip = equipmentRepository.findAll().stream()
                .filter(e -> e.getCurrentRoom() != null && e.getCurrentRoom().getRoomId().equals(roomId))
                .collect(Collectors.toList());
        boolean brokenEquip = roomEquip.stream().anyMatch(e -> e.getStatus() == EquipmentStatus.MAINTENANCE
                || e.getStatus() == EquipmentStatus.DAMAGED
                || e.getOperationalStatus() == OperationalStatus.UNDER_MAINTENANCE);

        List<WasteBin> roomBins = wasteBinRepository.findByRoom_RoomId(roomId);
        boolean fullBins = roomBins.stream().anyMatch(b -> b.getFillPercentage() >= 85);
        boolean activeSpill = wasteLogRepository.findAll().stream()
                .anyMatch(w -> w.getRoom() != null && w.getRoom().getRoomId().equals(roomId)
                        && w.getHazardStatus() == HazardStatus.SPILL_INCIDENT);

        boolean cleaningComplete = openCleaningTasks.isEmpty()
                && room.getReadinessStatus() != ReadinessStatus.DIRTY_PENDING_CLEAN
                && room.getReadinessStatus() != ReadinessStatus.DISINFECTION_IN_PROGRESS;
        boolean hygienePassed = !checklistFailed && room.getReadinessStatus() != ReadinessStatus.DIRTY_PENDING_CLEAN;
        boolean linenReady = !dirtyOrBrokenBed && !damagedOrDueLinen;
        boolean equipmentReady = !brokenEquip && room.getReadinessStatus() != ReadinessStatus.MAINTENANCE_REQUIRED;
        boolean wasteCleared = !fullBins && !activeSpill;

        List<String> missing = new ArrayList<>();
        if (!cleaningComplete) missing.add("Pending cleaning/disinfection tasks or dirty status");
        if (!hygienePassed) missing.add("Hygiene checklist incomplete or sanitization verification pending");
        if (!linenReady) missing.add("Bed linen strip/change required or clean linen unavailable");
        if (!equipmentReady) missing.add("Medical equipment in room under maintenance/damaged");
        if (!wasteCleared) missing.add("Biomedical waste bin full (>=85%) or spill incident unresolved");

        int passedPillars = (cleaningComplete ? 1 : 0) + (hygienePassed ? 1 : 0)
                + (linenReady ? 1 : 0) + (equipmentReady ? 1 : 0) + (wasteCleared ? 1 : 0);
        double score = passedPillars * 20.0;
        boolean ready = missing.isEmpty() && room.getReadinessStatus() != ReadinessStatus.OCCUPIED
                && room.getReadinessStatus() != ReadinessStatus.MAINTENANCE_REQUIRED;

        if (persistLog) {
            RoomReadinessLog rlog = new RoomReadinessLog();
            rlog.setRoom(room);
            rlog.setWard(room.getWard());
            rlog.setReadinessStatus(ready ? ReadinessStatus.READY_FOR_USE : room.getReadinessStatus());
            rlog.setReadinessScore(BigDecimal.valueOf(score));
            rlog.setCleaningComplete(cleaningComplete);
            rlog.setHygienePassed(hygienePassed);
            rlog.setLinenReady(linenReady);
            rlog.setEquipmentReady(equipmentReady);
            rlog.setWasteCleared(wasteCleared);
            rlog.setMissingRequirements(missing.isEmpty() ? "All hygiene and resource checks passed" : String.join("; ", missing));
            User cur = resolveCurrentUser();
            rlog.setEvaluatedBy(cur);
            rlog.setEvaluatedByName(cur != null ? cur.getFullName() : "Readiness Intelligence Engine");
            rlog.setEvaluatedAt(LocalDateTime.now());
            readinessLogRepository.save(rlog);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("roomId", roomId);
        out.put("roomNumber", room.getRoomNumber());
        out.put("qrCodeIdentifier", room.getQrCodeIdentifier());
        out.put("roomType", room.getRoomType().name());
        out.put("wardId", wardId);
        out.put("wardName", room.getWard() != null ? room.getWard().getName() : null);
        out.put("currentStatus", room.getReadinessStatus().name());
        out.put("computedReady", ready);
        out.put("readinessScore", score);
        out.put("cleaningComplete", cleaningComplete);
        out.put("hygienePassed", hygienePassed);
        out.put("linenReady", linenReady);
        out.put("equipmentReady", equipmentReady);
        out.put("wasteCleared", wasteCleared);
        out.put("missingRequirements", missing);
        out.put("lastCleanedAt", room.getLastCleanedAt());
        return out;
    }

    private List<String> collectActiveBlockers(Room room, boolean requireCleanState) {
        Long roomId = room.getRoomId();
        List<String> blockers = new ArrayList<>();

        long openTasks = taskRepository.findByTargetRoom_RoomId(roomId).stream()
                .filter(t -> t.getStatus() == TaskStatus.PENDING || t.getStatus() == TaskStatus.ASSIGNED
                        || t.getStatus() == TaskStatus.IN_PROGRESS || t.getStatus() == TaskStatus.OVERDUE)
                .count();
        if (openTasks > 0) blockers.add(openTasks + " open/overdue cleaning task(s)");

        List<CleaningChecklist> chks = checklistRepository.findByRoom_RoomIdOrderByCreatedAtDesc(roomId);
        if (!chks.isEmpty() && Boolean.FALSE.equals(chks.get(0).getAllRequiredPassed())) {
            blockers.add("Mandatory cleaning checklist failed (" + chks.get(0).getChecklistCode() + ")");
        }

        if (requireCleanState && (room.getReadinessStatus() == ReadinessStatus.DIRTY_PENDING_CLEAN
                || room.getReadinessStatus() == ReadinessStatus.DISINFECTION_IN_PROGRESS)) {
            blockers.add("Room cleaning status is still " + room.getReadinessStatus().name());
        }

        long badBeds = bedRepository.findByRoom_RoomId(roomId).stream()
                .filter(b -> b.getOperationalStatus() == OperationalStatus.DIRTY_PENDING_STRIP
                        || b.getOperationalStatus() == OperationalStatus.MAINTENANCE_OUT_OF_SERVICE)
                .count();
        if (badBeds > 0) blockers.add(badBeds + " bed(s) require linen strip or maintenance");

        long badEquip = equipmentRepository.findAll().stream()
                .filter(e -> e.getCurrentRoom() != null && e.getCurrentRoom().getRoomId().equals(roomId))
                .filter(e -> e.getStatus() == EquipmentStatus.MAINTENANCE || e.getStatus() == EquipmentStatus.DAMAGED)
                .count();
        if (badEquip > 0) blockers.add(badEquip + " room equipment unit(s) non-operational");

        long fullBins = wasteBinRepository.findByRoom_RoomId(roomId).stream()
                .filter(b -> b.getFillPercentage() >= 90)
                .count();
        if (fullBins > 0) blockers.add(fullBins + " waste bin(s) >=90% capacity");

        return blockers;
    }

    private void saveReadinessLog(Room room, boolean passed, List<String> blockers) {
        RoomReadinessLog rlog = new RoomReadinessLog();
        rlog.setRoom(room);
        rlog.setWard(room.getWard());
        rlog.setReadinessStatus(passed ? ReadinessStatus.READY_FOR_USE : room.getReadinessStatus());
        rlog.setReadinessScore(BigDecimal.valueOf(passed ? 100.0 : Math.max(0.0, 100.0 - blockers.size() * 20.0)));
        rlog.setCleaningComplete(passed);
        rlog.setHygienePassed(passed);
        rlog.setLinenReady(passed);
        rlog.setEquipmentReady(passed);
        rlog.setWasteCleared(passed);
        rlog.setMissingRequirements(String.join("; ", blockers));
        User cur = resolveCurrentUser();
        rlog.setEvaluatedBy(cur);
        rlog.setEvaluatedByName(cur != null ? cur.getFullName() : "Readiness Engine");
        rlog.setEvaluatedAt(LocalDateTime.now());
        readinessLogRepository.save(rlog);
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }
}
