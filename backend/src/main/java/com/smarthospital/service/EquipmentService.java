package com.smarthospital.service;

import com.smarthospital.dto.*;
import com.smarthospital.exception.DuplicateResourceException;
import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.Equipment;
import com.smarthospital.model.EquipmentHistory;
import com.smarthospital.model.MaintenanceLog;
import com.smarthospital.model.Room;
import com.smarthospital.model.Ward;
import com.smarthospital.model.enums.EquipmentCategory;
import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.EquipmentStatus;
import com.smarthospital.repository.EquipmentHistoryRepository;
import com.smarthospital.repository.EquipmentRepository;
import com.smarthospital.repository.MaintenanceLogRepository;
import com.smarthospital.repository.RoomRepository;
import com.smarthospital.repository.WardRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class EquipmentService {

    private final EquipmentRepository equipmentRepository;
    private final EquipmentHistoryRepository equipmentHistoryRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;

    @Autowired(required = false)
    private AuditService auditService;

    public EquipmentService(EquipmentRepository equipmentRepository,
                            EquipmentHistoryRepository equipmentHistoryRepository,
                            MaintenanceLogRepository maintenanceLogRepository,
                            WardRepository wardRepository,
                            RoomRepository roomRepository) {
        this.equipmentRepository = equipmentRepository;
        this.equipmentHistoryRepository = equipmentHistoryRepository;
        this.maintenanceLogRepository = maintenanceLogRepository;
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
    }

    private String getCurrentStaff() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !auth.getName().equals("anonymousUser")) {
            return auth.getName();
        }
        return "Biomedical Engineering Specialist";
    }

    @Transactional
    public List<EquipmentResponse> detectAndFlagMaintenanceDue() {
        LocalDate today = LocalDate.now();
        List<Equipment> all = equipmentRepository.findAll();
        List<EquipmentResponse> flagged = new ArrayList<>();

        for (Equipment eq : all) {
            if (eq.getNextMaintenanceDue() != null && !eq.getNextMaintenanceDue().isAfter(today)) {
                // If not already in MAINTENANCE or RETIRED, auto-transition to MAINTENANCE
                if (eq.getStatus() != EquipmentStatus.MAINTENANCE && eq.getStatus() != EquipmentStatus.RETIRED) {
                    EquipmentStatus oldStatus = eq.getStatus();
                    eq.setStatus(EquipmentStatus.MAINTENANCE);
                    equipmentRepository.save(eq);

                    EquipmentHistory history = new EquipmentHistory(
                            eq,
                            "AUTO_MAINTENANCE_DUE_FLAG",
                            oldStatus,
                            EquipmentStatus.MAINTENANCE,
                            eq.getLocationName(),
                            eq.getLocationName(),
                            eq.getCondition(),
                            eq.getCondition(),
                            "System (Auto-Maintenance Monitor)",
                            "Automatic maintenance-due detection: Next maintenance scheduled date (" + eq.getNextMaintenanceDue() + ") has elapsed. Equipment status transitioned to MAINTENANCE."
                    );
                    equipmentHistoryRepository.save(history);
                    if (auditService != null) {
                        auditService.logStateChange("EQUIPMENT_MAINTENANCE_FLAGGED", "EQUIPMENT", eq.getEquipmentCode(),
                                oldStatus != null ? Map.of("status", oldStatus.name()) : null,
                                Map.of("status", EquipmentStatus.MAINTENANCE.name()),
                                "Auto-flagged overdue maintenance on equipment " + eq.getEquipmentCode());
                    }
                    flagged.add(mapToResponse(eq));
                }
            }
        }
        return flagged;
    }

    @Transactional
    public List<EquipmentResponse> getAll(String keyword,
                                          EquipmentCategory category,
                                          EquipmentStatus status,
                                          EquipmentCondition condition,
                                          Boolean maintenanceDue) {
        // Run auto maintenance check first to keep statuses up to date
        detectAndFlagMaintenanceDue();

        List<Equipment> list = equipmentRepository.findAllByOrderByCreatedAtDesc();

        return list.stream()
                .filter(eq -> {
                    if (keyword == null || keyword.isBlank()) return true;
                    String q = keyword.trim().toLowerCase();
                    boolean nameMatch = eq.getName() != null && eq.getName().toLowerCase().contains(q);
                    boolean codeMatch = eq.getEquipmentCode() != null && eq.getEquipmentCode().toLowerCase().contains(q);
                    boolean snMatch = eq.getSerialNumber() != null && eq.getSerialNumber().toLowerCase().contains(q);
                    boolean qrMatch = eq.getQrCodeIdentifier() != null && eq.getQrCodeIdentifier().toLowerCase().contains(q);
                    boolean locMatch = eq.getLocationName() != null && eq.getLocationName().toLowerCase().contains(q);
                    boolean mfgMatch = eq.getManufacturer() != null && eq.getManufacturer().toLowerCase().contains(q);
                    return nameMatch || codeMatch || snMatch || qrMatch || locMatch || mfgMatch;
                })
                .filter(eq -> category == null || eq.getCategory() == category)
                .filter(eq -> status == null || eq.getStatus() == status)
                .filter(eq -> condition == null || eq.getCondition() == condition)
                .filter(eq -> {
                    if (maintenanceDue == null) return true;
                    if (Boolean.TRUE.equals(maintenanceDue)) {
                        return eq.isMaintenanceDue();
                    } else {
                        return !eq.isMaintenanceDue();
                    }
                })
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public EquipmentResponse getById(Long id) {
        Equipment eq = equipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with ID: " + id));
        return mapToResponse(eq);
    }

    @Transactional(readOnly = true)
    public EquipmentResponse getByCodeOrQr(String identifier) {
        String trimmed = identifier.trim();
        Optional<Equipment> eq = equipmentRepository.findByEquipmentCode(trimmed);
        if (eq.isEmpty()) {
            eq = equipmentRepository.findByQrCodeIdentifier(trimmed);
        }
        if (eq.isEmpty()) {
            eq = equipmentRepository.findBySerialNumber(trimmed);
        }
        return eq.map(this::mapToResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with identifier: " + identifier));
    }

    @Transactional
    public EquipmentResponse create(EquipmentRequest req) {
        // Generate or validate equipment code
        String code = req.getEquipmentCode();
        if (code == null || code.isBlank()) {
            code = "EQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        } else {
            code = code.trim();
            if (equipmentRepository.existsByEquipmentCode(code)) {
                throw new DuplicateResourceException("Equipment code '" + code + "' already exists.");
            }
        }

        // Generate or validate serial number
        String sn = req.getSerialNumber();
        if (sn == null || sn.isBlank()) {
            sn = "SN-" + System.currentTimeMillis() + "-" + (int)(Math.random() * 900 + 100);
        } else {
            sn = sn.trim();
            if (equipmentRepository.existsBySerialNumber(sn)) {
                throw new DuplicateResourceException("Serial number '" + sn + "' already registered.");
            }
        }

        // Generate or validate QR code identifier
        String qr = req.getQrCodeIdentifier();
        if (qr == null || qr.isBlank()) {
            qr = "EQUIP-" + (equipmentRepository.count() + 501);
        } else {
            qr = qr.trim();
        }

        Equipment eq = new Equipment();
        eq.setEquipmentCode(code);
        eq.setSerialNumber(sn);
        eq.setName(req.getName().trim());
        eq.setCategory(req.getCategory());
        eq.setStatus(req.getStatus() != null ? req.getStatus() : EquipmentStatus.AVAILABLE);
        eq.setCondition(req.getCondition() != null ? req.getCondition() : EquipmentCondition.GOOD);
        eq.setPurchaseDate(req.getPurchaseDate() != null ? req.getPurchaseDate() : LocalDate.now());
        eq.setLastMaintenanceDate(req.getLastMaintenanceDate());

        if (req.getNextMaintenanceDue() != null) {
            eq.setNextMaintenanceDue(req.getNextMaintenanceDue());
        } else {
            eq.setNextMaintenanceDue(LocalDate.now().plusMonths(6));
        }

        eq.setQrCodeIdentifier(qr);
        eq.setModelNumber(req.getModelNumber());
        eq.setManufacturer(req.getManufacturer());
        eq.setNotes(req.getNotes());

        // Resolve location
        if (req.getRoomId() != null) {
            Room room = roomRepository.findById(req.getRoomId()).orElse(null);
            if (room != null) {
                eq.setCurrentRoom(room);
                eq.setCurrentWard(room.getWard());
                eq.setLocationName("Room " + room.getRoomNumber() + (room.getWard() != null ? " (" + room.getWard().getName() + ")" : ""));
            }
        } else if (req.getWardId() != null) {
            Ward ward = wardRepository.findById(req.getWardId()).orElse(null);
            if (ward != null) {
                eq.setCurrentWard(ward);
                eq.setLocationName(ward.getName());
            }
        }

        if (eq.getLocationName() == null || eq.getLocationName().isBlank()) {
            String resolvedLoc = req.resolveLocation();
            if (resolvedLoc != null) {
                eq.setLocationName(resolvedLoc);
            } else {
                eq.setLocationName("Central Biomedical Storage Depot");
            }
        }

        Equipment saved = equipmentRepository.save(eq);

        // Record initial history
        EquipmentHistory history = new EquipmentHistory(
                saved,
                "INITIAL_REGISTRATION",
                null,
                saved.getStatus(),
                null,
                saved.getLocationName(),
                null,
                saved.getCondition(),
                getCurrentStaff(),
                "Equipment unit onboarded into hospital inventory with QR Code: " + saved.getQrCodeIdentifier()
        );
        equipmentHistoryRepository.save(history);

        return mapToResponse(saved);
    }

    @Transactional
    public EquipmentResponse update(Long id, EquipmentRequest req) {
        Equipment eq = equipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with ID: " + id));

        EquipmentStatus prevStatus = eq.getStatus();
        String prevLocation = eq.getLocationName();
        EquipmentCondition prevCondition = eq.getCondition();

        if (req.getName() != null && !req.getName().isBlank()) {
            eq.setName(req.getName().trim());
        }
        if (req.getCategory() != null) {
            eq.setCategory(req.getCategory());
        }
        if (req.getStatus() != null) {
            eq.setStatus(req.getStatus());
        }
        if (req.getCondition() != null) {
            eq.setCondition(req.getCondition());
        }
        if (req.getPurchaseDate() != null) {
            eq.setPurchaseDate(req.getPurchaseDate());
        }
        if (req.getLastMaintenanceDate() != null) {
            eq.setLastMaintenanceDate(req.getLastMaintenanceDate());
        }
        if (req.getNextMaintenanceDue() != null) {
            eq.setNextMaintenanceDue(req.getNextMaintenanceDue());
        }
        if (req.getModelNumber() != null) {
            eq.setModelNumber(req.getModelNumber().trim());
        }
        if (req.getManufacturer() != null) {
            eq.setManufacturer(req.getManufacturer().trim());
        }
        if (req.getNotes() != null) {
            eq.setNotes(req.getNotes().trim());
        }
        String resolvedLoc = req.resolveLocation();
        if (resolvedLoc != null) {
            eq.setLocationName(resolvedLoc);
        }

        // Room/Ward reassignment if given
        if (req.getRoomId() != null) {
            Room room = roomRepository.findById(req.getRoomId()).orElse(null);
            if (room != null) {
                eq.setCurrentRoom(room);
                eq.setCurrentWard(room.getWard());
                eq.setLocationName("Room " + room.getRoomNumber() + (room.getWard() != null ? " (" + room.getWard().getName() + ")" : ""));
            }
        } else if (req.getWardId() != null) {
            Ward ward = wardRepository.findById(req.getWardId()).orElse(null);
            if (ward != null) {
                eq.setCurrentWard(ward);
                eq.setLocationName(ward.getName());
            }
        }

        Equipment updated = equipmentRepository.save(eq);

        // Record history if status, location, or condition changed
        boolean statusChanged = prevStatus != updated.getStatus();
        boolean locationChanged = prevLocation != null && !prevLocation.equalsIgnoreCase(updated.getLocationName());
        boolean conditionChanged = prevCondition != updated.getCondition();

        if (statusChanged || locationChanged || conditionChanged) {
            String action = "UPDATED";
            if (statusChanged && !locationChanged) action = "STATUS_UPDATE";
            else if (locationChanged && !statusChanged) action = "LOCATION_TRANSFER";
            else if (conditionChanged) action = "CONDITION_UPDATE";

            StringBuilder notes = new StringBuilder("Equipment profile modified: ");
            if (statusChanged) notes.append("Status changed from ").append(prevStatus).append(" to ").append(updated.getStatus()).append(". ");
            if (locationChanged) notes.append("Location moved from '").append(prevLocation).append("' to '").append(updated.getLocationName()).append("'. ");
            if (conditionChanged) notes.append("Condition changed from ").append(prevCondition).append(" to ").append(updated.getCondition()).append(". ");

            EquipmentHistory history = new EquipmentHistory(
                    updated,
                    action,
                    prevStatus,
                    updated.getStatus(),
                    prevLocation,
                    updated.getLocationName(),
                    prevCondition,
                    updated.getCondition(),
                    getCurrentStaff(),
                    notes.toString().trim()
            );
            equipmentHistoryRepository.save(history);
        }

        return mapToResponse(updated);
    }

    @Transactional
    public void delete(Long id) {
        Equipment eq = equipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with ID: " + id));

        // Soft-delete: mark as RETIRED and log history
        EquipmentStatus prevStatus = eq.getStatus();
        eq.setStatus(EquipmentStatus.RETIRED);
        equipmentRepository.save(eq);

        EquipmentHistory history = new EquipmentHistory(
                eq,
                "DECOMMISSIONED_RETIRED",
                prevStatus,
                EquipmentStatus.RETIRED,
                eq.getLocationName(),
                "Decommissioned Depot",
                eq.getCondition(),
                EquipmentCondition.CRITICAL,
                getCurrentStaff(),
                "Equipment unit permanently decommissioned and marked as RETIRED."
        );
        equipmentHistoryRepository.save(history);
    }

    @Transactional
    public MaintenanceLogResponse recordMaintenance(Long equipmentId, MaintenanceLogRequest req) {
        Equipment eq = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with ID: " + equipmentId));

        EquipmentStatus prevStatus = eq.getStatus();
        EquipmentCondition prevCondition = eq.getCondition();

        MaintenanceLog log = new MaintenanceLog();
        log.setEquipment(eq);
        log.setMaintenanceType(req.getMaintenanceType());
        log.setPartsReplaced(req.getPartsReplaced());
        log.setCost(req.getCost() != null ? req.getCost() : BigDecimal.ZERO);
        log.setStatus(req.getStatus() != null && !req.getStatus().isBlank() ? req.getStatus() : "SUCCESSFUL_PASSED");
        log.setNextScheduledDate(req.getNextScheduledDate());
        log.setRemarks(req.getRemarks());
        log.setPerformedAt(LocalDateTime.now());

        String staffName = req.getPerformedByStaffName();
        if (staffName == null || staffName.isBlank()) {
            staffName = getCurrentStaff();
        }
        log.setPerformedByStaffName(staffName);

        MaintenanceLog savedLog = maintenanceLogRepository.save(log);

        // Update equipment dates
        eq.setLastMaintenanceDate(LocalDate.now());
        eq.setNextMaintenanceDue(req.getNextScheduledDate());

        // Update condition if specified
        EquipmentCondition targetCondition = req.getUpdateConditionTo() != null ? req.getUpdateConditionTo() : req.getConditionAfter();
        if (targetCondition != null) {
            eq.setCondition(targetCondition);
        }

        // Update status if specified, or if equipment was in MAINTENANCE, return it to AVAILABLE
        if (req.getUpdateEquipmentStatusTo() != null) {
            eq.setStatus(req.getUpdateEquipmentStatusTo());
        } else if (eq.getStatus() == EquipmentStatus.MAINTENANCE) {
            eq.setStatus(EquipmentStatus.AVAILABLE);
        }

        equipmentRepository.save(eq);

        // Record history log
        EquipmentHistory history = new EquipmentHistory(
                eq,
                "MAINTENANCE_PERFORMED",
                prevStatus,
                eq.getStatus(),
                eq.getLocationName(),
                eq.getLocationName(),
                prevCondition,
                eq.getCondition(),
                staffName,
                "Service type: " + req.getMaintenanceType() + ". Remarks: " + (req.getRemarks() != null ? req.getRemarks() : "None") + ". Next due: " + req.getNextScheduledDate()
        );
        equipmentHistoryRepository.save(history);

        return mapToMaintenanceResponse(savedLog);
    }

    @Transactional(readOnly = true)
    public List<MaintenanceLogResponse> getMaintenanceRecords(Long equipmentId) {
        if (!equipmentRepository.existsById(equipmentId)) {
            throw new ResourceNotFoundException("Equipment not found with ID: " + equipmentId);
        }
        return maintenanceLogRepository.findByEquipment_EquipmentIdOrderByPerformedAtDesc(equipmentId)
                .stream()
                .map(this::mapToMaintenanceResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EquipmentHistoryResponse> getEquipmentHistory(Long equipmentId) {
        if (!equipmentRepository.existsById(equipmentId)) {
            throw new ResourceNotFoundException("Equipment not found with ID: " + equipmentId);
        }
        return equipmentHistoryRepository.findByEquipment_EquipmentIdOrderByRecordedAtDesc(equipmentId)
                .stream()
                .map(this::mapToHistoryResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<EquipmentHistoryResponse> getAllHistory() {
        return equipmentHistoryRepository.findAllByOrderByRecordedAtDesc()
                .stream()
                .map(this::mapToHistoryResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public EquipmentStatsResponse getStats() {
        List<Equipment> list = equipmentRepository.findAll();
        EquipmentStatsResponse stats = new EquipmentStatsResponse();

        stats.setTotalEquipment(list.size());
        stats.setAvailableCount(list.stream().filter(e -> e.getStatus() == EquipmentStatus.AVAILABLE).count());
        stats.setInUseCount(list.stream().filter(e -> e.getStatus() == EquipmentStatus.IN_USE).count());
        stats.setMaintenanceCount(list.stream().filter(e -> e.getStatus() == EquipmentStatus.MAINTENANCE).count());
        stats.setDamagedCount(list.stream().filter(e -> e.getStatus() == EquipmentStatus.DAMAGED).count());
        stats.setRetiredCount(list.stream().filter(e -> e.getStatus() == EquipmentStatus.RETIRED).count());
        long dueCount = list.stream().filter(Equipment::isMaintenanceDue).count();
        stats.setMaintenanceDueCount(dueCount);
        stats.setOverdueMaintenanceCount(dueCount);
        stats.setTotalMaintenanceRecords(maintenanceLogRepository.count());

        Map<String, Long> categoryMap = new HashMap<>();
        for (EquipmentCategory cat : EquipmentCategory.values()) {
            long count = list.stream().filter(e -> e.getCategory() == cat).count();
            if (count > 0) categoryMap.put(cat.name(), count);
        }
        stats.setCategoryCounts(categoryMap);

        Map<String, Long> conditionMap = new HashMap<>();
        for (EquipmentCondition cond : EquipmentCondition.values()) {
            long count = list.stream().filter(e -> e.getCondition() == cond).count();
            if (count > 0) conditionMap.put(cond.name(), count);
        }
        stats.setConditionCounts(conditionMap);

        return stats;
    }

    private EquipmentResponse mapToResponse(Equipment eq) {
        EquipmentResponse res = new EquipmentResponse();
        res.setEquipmentId(eq.getEquipmentId());
        res.setEquipmentCode(eq.getEquipmentCode());
        res.setName(eq.getName());
        res.setCategory(eq.getCategory());
        res.setLocation(eq.getLocationName());
        res.setLocationName(eq.getLocationName());
        res.setStatus(eq.getStatus());
        res.setPurchaseDate(eq.getPurchaseDate());
        res.setLastMaintenanceDate(eq.getLastMaintenanceDate());
        res.setNextMaintenanceDue(eq.getNextMaintenanceDue());
        res.setCondition(eq.getCondition());
        res.setSerialNumber(eq.getSerialNumber());
        res.setQrCodeIdentifier(eq.getQrCodeIdentifier());
        res.setModelNumber(eq.getModelNumber());
        res.setManufacturer(eq.getManufacturer());
        res.setNotes(eq.getNotes());
        res.setCreatedAt(eq.getCreatedAt());
        res.setUpdatedAt(eq.getUpdatedAt());

        boolean due = eq.isMaintenanceDue();
        res.setMaintenanceDue(due);

        if (eq.getNextMaintenanceDue() != null) {
            long days = ChronoUnit.DAYS.between(LocalDate.now(), eq.getNextMaintenanceDue());
            res.setDaysUntilMaintenance(days);
        } else {
            res.setDaysUntilMaintenance(0);
        }

        try {
            int count = maintenanceLogRepository.findByEquipment_EquipmentIdOrderByPerformedAtDesc(eq.getEquipmentId()).size();
            res.setMaintenanceCount(count);
        } catch (Exception e) {
            res.setMaintenanceCount(0);
        }

        return res;
    }

    private MaintenanceLogResponse mapToMaintenanceResponse(MaintenanceLog log) {
        MaintenanceLogResponse res = new MaintenanceLogResponse();
        res.setMaintenanceLogId(log.getMaintenanceLogId());
        if (log.getEquipment() != null) {
            res.setEquipmentId(log.getEquipment().getEquipmentId());
            res.setEquipmentCode(log.getEquipment().getEquipmentCode());
            res.setEquipmentName(log.getEquipment().getName());
        }
        res.setMaintenanceType(log.getMaintenanceType());
        res.setPartsReplaced(log.getPartsReplaced());
        res.setCost(log.getCost());
        res.setStatus(log.getStatus());
        res.setNextScheduledDate(log.getNextScheduledDate());
        res.setRemarks(log.getRemarks());
        String staff = log.getPerformedByStaffName() != null ? log.getPerformedByStaffName() :
                (log.getPerformedBy() != null ? log.getPerformedBy().getFullName() : "Biomedical Specialist");
        res.setPerformedByStaff(staff);
        res.setPerformedByStaffName(staff);
        res.setPerformedAt(log.getPerformedAt());
        res.setCreatedAt(log.getCreatedAt());
        return res;
    }

    private EquipmentHistoryResponse mapToHistoryResponse(EquipmentHistory h) {
        EquipmentHistoryResponse res = new EquipmentHistoryResponse();
        res.setHistoryId(h.getHistoryId());
        if (h.getEquipment() != null) {
            res.setEquipmentId(h.getEquipment().getEquipmentId());
            res.setEquipmentCode(h.getEquipment().getEquipmentCode());
            res.setEquipmentName(h.getEquipment().getName());
        }
        res.setAction(h.getAction());
        res.setPreviousStatus(h.getPreviousStatus());
        res.setNewStatus(h.getNewStatus());
        res.setPreviousLocation(h.getPreviousLocation());
        res.setNewLocation(h.getNewLocation());
        res.setPreviousCondition(h.getPreviousCondition());
        res.setNewCondition(h.getNewCondition());
        res.setPerformedBy(h.getPerformedBy());
        res.setNotes(h.getNotes());
        res.setRecordedAt(h.getRecordedAt());
        return res;
    }
}
