package com.smarthospital.service;

import com.smarthospital.dto.MaintenanceDtos;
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
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MaintenanceService {

    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentHistoryRepository equipmentHistoryRepository;
    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public MaintenanceService(MaintenanceRequestRepository maintenanceRequestRepository,
                              MaintenanceLogRepository maintenanceLogRepository,
                              EquipmentRepository equipmentRepository,
                              EquipmentHistoryRepository equipmentHistoryRepository,
                              WardRepository wardRepository,
                              RoomRepository roomRepository,
                              UserRepository userRepository,
                              AuditService auditService) {
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.maintenanceLogRepository = maintenanceLogRepository;
        this.equipmentRepository = equipmentRepository;
        this.equipmentHistoryRepository = equipmentHistoryRepository;
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<MaintenanceDtos.Response> listRequests(MaintenanceRequestStatus status,
                                                       MaintenancePriority priority,
                                                       Long equipmentId,
                                                       Integer wardId) {
        return maintenanceRequestRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> priority == null || r.getPriority() == priority)
                .filter(r -> equipmentId == null || (r.getEquipment() != null && r.getEquipment().getEquipmentId().equals(equipmentId)))
                .filter(r -> wardId == null || (r.getWard() != null && r.getWard().getWardId().equals(wardId)))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public MaintenanceDtos.Response getRequest(Long id) {
        MaintenanceRequest req = maintenanceRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance request not found: " + id));
        return toResponse(req);
    }

    @Transactional
    public MaintenanceDtos.Response createRequest(MaintenanceDtos.CreateRequest dto, boolean isFaultReport) {
        MaintenanceRequest req = new MaintenanceRequest();
        req.setRequestCode("MNT-REQ-" + System.currentTimeMillis() % 1000000);
        req.setTitle(dto.getTitle().trim());
        req.setProblemDescription(dto.getProblemDescription().trim());
        req.setMaintenanceType(dto.getMaintenanceType() != null ? dto.getMaintenanceType()
                : (isFaultReport ? MaintenanceType.CORRECTIVE_BREAKDOWN : MaintenanceType.PREVENTIVE_PLANNED));
        req.setPriority(dto.getPriority() != null ? dto.getPriority()
                : (isFaultReport ? MaintenancePriority.HIGH : MaintenancePriority.MEDIUM));
        req.setScheduledDate(dto.getScheduledDate());
        req.setPreventiveIntervalDays(dto.getPreventiveIntervalDays());

        User current = resolveCurrentUser();
        req.setRequestedBy(current);
        req.setRequestedByName(current != null ? current.getFullName() : "Hospital Staff");

        if (dto.getAssignedToUserId() != null) {
            User tech = userRepository.findById(dto.getAssignedToUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Technician not found: " + dto.getAssignedToUserId()));
            req.setAssignedTo(tech);
            req.setAssignedTechnicianName(tech.getFullName());
            req.setStatus(dto.getScheduledDate() != null ? MaintenanceRequestStatus.SCHEDULED : MaintenanceRequestStatus.ASSIGNED);
        } else if (dto.getAssignedTechnicianName() != null && !dto.getAssignedTechnicianName().isBlank()) {
            req.setAssignedTechnicianName(dto.getAssignedTechnicianName().trim());
            req.setStatus(dto.getScheduledDate() != null ? MaintenanceRequestStatus.SCHEDULED : MaintenanceRequestStatus.ASSIGNED);
        } else if (dto.getScheduledDate() != null) {
            req.setStatus(MaintenanceRequestStatus.SCHEDULED);
        } else {
            req.setStatus(MaintenanceRequestStatus.REQUESTED);
        }

        if (dto.getEquipmentId() != null) {
            Equipment equip = equipmentRepository.findById(dto.getEquipmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Equipment not found: " + dto.getEquipmentId()));
            req.setEquipment(equip);
            req.setWard(equip.getCurrentWard());
            req.setRoom(equip.getCurrentRoom());

            if (isFaultReport || Boolean.TRUE.equals(dto.getFaultReport())) {
                EquipmentStatus prevStatus = equip.getStatus();
                EquipmentCondition prevCond = equip.getCondition();
                equip.setStatus(EquipmentStatus.MAINTENANCE);
                equip.setOperationalStatus(OperationalStatus.UNDER_MAINTENANCE);
                if (req.getPriority() == MaintenancePriority.HIGH || req.getPriority() == MaintenancePriority.CRITICAL) {
                    equip.setCondition(EquipmentCondition.CRITICAL);
                } else {
                    equip.setCondition(EquipmentCondition.POOR);
                }
                equipmentRepository.save(equip);
                equipmentHistoryRepository.save(new EquipmentHistory(
                        equip,
                        "FAULT_REPORTED",
                        prevStatus,
                        equip.getStatus(),
                        equip.getLocationName(),
                        equip.getLocationName(),
                        prevCond,
                        equip.getCondition(),
                        req.getRequestedByName(),
                        "Fault reported: " + req.getTitle()
                ));
            }
        }

        if (dto.getWardId() != null) {
            Ward ward = wardRepository.findById(dto.getWardId())
                    .orElseThrow(() -> new ResourceNotFoundException("Ward not found: " + dto.getWardId()));
            req.setWard(ward);
        }
        if (dto.getRoomId() != null) {
            Room room = roomRepository.findById(dto.getRoomId())
                    .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + dto.getRoomId()));
            req.setRoom(room);
            if (req.getWard() == null) req.setWard(room.getWard());
        }

        MaintenanceRequest saved = maintenanceRequestRepository.save(req);
        auditService.logStateChange(
                isFaultReport ? "MAINTENANCE_FAULT_REPORTED" : "MAINTENANCE_REQUEST_CREATED",
                "MAINTENANCE_REQUEST",
                saved.getRequestCode(),
                null,
                Map.of("status", saved.getStatus().name(), "priority", saved.getPriority().name()),
                (isFaultReport ? "Fault reported: " : "Maintenance request created: ") + saved.getTitle()
        );
        return toResponse(saved);
    }

    @Transactional
    public MaintenanceDtos.Response assignAndSchedule(Long id, MaintenanceDtos.AssignRequest dto) {
        MaintenanceRequest req = maintenanceRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance request not found: " + id));
        String prevStatus = req.getStatus().name();

        if (dto.getAssignedToUserId() != null) {
            User tech = userRepository.findById(dto.getAssignedToUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + dto.getAssignedToUserId()));
            req.setAssignedTo(tech);
            req.setAssignedTechnicianName(tech.getFullName());
        } else if (dto.getAssignedTechnicianName() != null && !dto.getAssignedTechnicianName().isBlank()) {
            req.setAssignedTechnicianName(dto.getAssignedTechnicianName().trim());
        }

        if (dto.getScheduledDate() != null) {
            req.setScheduledDate(dto.getScheduledDate());
            if (req.getStatus() == MaintenanceRequestStatus.REQUESTED || req.getStatus() == MaintenanceRequestStatus.ASSIGNED) {
                req.setStatus(MaintenanceRequestStatus.SCHEDULED);
            }
        } else if (req.getStatus() == MaintenanceRequestStatus.REQUESTED) {
            req.setStatus(MaintenanceRequestStatus.ASSIGNED);
        }

        MaintenanceRequest saved = maintenanceRequestRepository.save(req);
        auditService.logStateChange("MAINTENANCE_ASSIGNED", "MAINTENANCE_REQUEST", saved.getRequestCode(),
                Map.of("status", prevStatus),
                Map.of("status", saved.getStatus().name(), "technician", String.valueOf(saved.getAssignedTechnicianName())),
                "Assigned/scheduled maintenance request " + saved.getRequestCode());
        return toResponse(saved);
    }

    @Transactional
    public MaintenanceDtos.Response startMaintenance(Long id) {
        MaintenanceRequest req = maintenanceRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance request not found: " + id));
        if (req.getStatus() == MaintenanceRequestStatus.COMPLETED || req.getStatus() == MaintenanceRequestStatus.VERIFIED) {
            throw new BadRequestException("Maintenance request is already completed");
        }
        String prev = req.getStatus().name();
        req.setStatus(MaintenanceRequestStatus.IN_PROGRESS);
        if (req.getStartedAt() == null) {
            req.setStartedAt(LocalDateTime.now());
        }
        if (req.getAssignedTo() == null) {
            User cur = resolveCurrentUser();
            if (cur != null) {
                req.setAssignedTo(cur);
                req.setAssignedTechnicianName(cur.getFullName());
            }
        }

        Equipment equip = req.getEquipment();
        if (equip != null) {
            equip.setStatus(EquipmentStatus.MAINTENANCE);
            equip.setOperationalStatus(OperationalStatus.UNDER_MAINTENANCE);
            equipmentRepository.save(equip);
        }

        MaintenanceRequest saved = maintenanceRequestRepository.save(req);
        auditService.logStateChange("MAINTENANCE_STARTED", "MAINTENANCE_REQUEST", saved.getRequestCode(),
                Map.of("status", prev), Map.of("status", saved.getStatus().name()),
                "Started repair work on " + saved.getRequestCode());
        return toResponse(saved);
    }

    @Transactional
    public MaintenanceDtos.Response completeMaintenance(Long id, MaintenanceDtos.CompleteRequest dto) {
        MaintenanceRequest req = maintenanceRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Maintenance request not found: " + id));
        if (req.getStatus() == MaintenanceRequestStatus.CANCELLED) {
            throw new BadRequestException("Cannot complete a cancelled maintenance request");
        }

        String prev = req.getStatus().name();
        LocalDateTime now = LocalDateTime.now();
        if (req.getStartedAt() == null) {
            req.setStartedAt(now.minusMinutes(30));
        }
        req.setCompletedAt(now);
        req.setStatus(MaintenanceRequestStatus.COMPLETED);
        req.setResolutionNotes(dto.getResolutionNotes() != null ? dto.getResolutionNotes() : "Maintenance completed and verified");

        long downtime = dto.getDowntimeMinutes() != null ? dto.getDowntimeMinutes()
                : Math.max(5L, Duration.between(req.getStartedAt(), now).toMinutes());
        req.setDowntimeMinutes(downtime);

        User performer = resolveCurrentUser();
        String performerName = performer != null ? performer.getFullName()
                : (req.getAssignedTechnicianName() != null ? req.getAssignedTechnicianName() : "Biomedical Engineer");

        Equipment equip = req.getEquipment();
        if (equip != null) {
            EquipmentStatus prevEqStatus = equip.getStatus();
            EquipmentCondition prevEqCond = equip.getCondition();
            LocalDate nextDue = dto.getNextScheduledDate() != null ? dto.getNextScheduledDate()
                    : LocalDate.now().plusDays(req.getPreventiveIntervalDays() != null ? req.getPreventiveIntervalDays() : 90);

            equip.setStatus(EquipmentStatus.AVAILABLE);
            equip.setOperationalStatus(OperationalStatus.AVAILABLE_STERILE);
            equip.setCondition(dto.getConditionAfter() != null ? dto.getConditionAfter() : EquipmentCondition.GOOD);
            equip.setLastMaintenanceDate(LocalDate.now());
            equip.setNextMaintenanceDue(nextDue);
            equipmentRepository.save(equip);

            MaintenanceLog mlog = new MaintenanceLog();
            mlog.setEquipment(equip);
            mlog.setPerformedBy(performer);
            mlog.setPerformedByStaffName(performerName);
            mlog.setMaintenanceType(req.getMaintenanceType());
            mlog.setPartsReplaced(dto.getPartsReplaced() != null ? dto.getPartsReplaced() : "Standard inspection & calibration parts");
            mlog.setCost(dto.getCost() != null ? dto.getCost() : BigDecimal.ZERO);
            mlog.setStatus("SUCCESSFUL_PASSED");
            mlog.setNextScheduledDate(nextDue);
            mlog.setRemarks(req.getResolutionNotes());
            mlog.setPerformedAt(now);
            maintenanceLogRepository.save(mlog);

            equipmentHistoryRepository.save(new EquipmentHistory(
                    equip,
                    "MAINTENANCE_COMPLETED",
                    prevEqStatus,
                    equip.getStatus(),
                    equip.getLocationName(),
                    equip.getLocationName(),
                    prevEqCond,
                    equip.getCondition(),
                    performerName,
                    "Completed " + req.getRequestCode() + " (Downtime: " + downtime + " min)"
            ));
        }

        MaintenanceRequest saved = maintenanceRequestRepository.save(req);
        auditService.logStateChange("MAINTENANCE_COMPLETED", "MAINTENANCE_REQUEST", saved.getRequestCode(),
                Map.of("status", prev),
                Map.of("status", saved.getStatus().name(), "downtimeMinutes", downtime),
                "Completed maintenance request " + saved.getRequestCode() + " (" + downtime + " min downtime)");
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMaintenanceStats() {
        List<MaintenanceRequest> all = maintenanceRequestRepository.findAll();
        long openCount = all.stream().filter(r -> r.getStatus() == MaintenanceRequestStatus.REQUESTED
                || r.getStatus() == MaintenanceRequestStatus.ASSIGNED
                || r.getStatus() == MaintenanceRequestStatus.SCHEDULED
                || r.getStatus() == MaintenanceRequestStatus.IN_PROGRESS).count();
        long inProgress = all.stream().filter(r -> r.getStatus() == MaintenanceRequestStatus.IN_PROGRESS).count();
        long completed = all.stream().filter(r -> r.getStatus() == MaintenanceRequestStatus.COMPLETED
                || r.getStatus() == MaintenanceRequestStatus.VERIFIED).count();
        long totalDowntime = all.stream().mapToLong(r -> r.getDowntimeMinutes() != null ? r.getDowntimeMinutes() : 0L).sum();

        LocalDate today = LocalDate.now();
        long overduePreventive = equipmentRepository.findAll().stream()
                .filter(e -> e.getNextMaintenanceDue() != null && e.getNextMaintenanceDue().isBefore(today))
                .count();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalRequests", all.size());
        stats.put("openRequests", openCount);
        stats.put("inProgressRequests", inProgress);
        stats.put("completedRequests", completed);
        stats.put("totalDowntimeMinutes", totalDowntime);
        stats.put("overduePreventiveEquipment", overduePreventive);
        stats.put("totalMaintenanceLogs", maintenanceLogRepository.count());
        return stats;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPreventiveSchedules() {
        LocalDate today = LocalDate.now();
        return equipmentRepository.findAll().stream()
                .filter(e -> e.getNextMaintenanceDue() != null)
                .sorted(Comparator.comparing(Equipment::getNextMaintenanceDue))
                .map(e -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("equipmentId", e.getEquipmentId());
                    row.put("equipmentCode", e.getEquipmentCode());
                    row.put("equipmentName", e.getName());
                    row.put("category", e.getCategory().name());
                    row.put("locationName", e.getLocationName());
                    row.put("lastMaintenanceDate", e.getLastMaintenanceDate());
                    row.put("nextMaintenanceDue", e.getNextMaintenanceDue());
                    row.put("overdue", e.getNextMaintenanceDue().isBefore(today));
                    row.put("dueSoon", !e.getNextMaintenanceDue().isAfter(today.plusDays(14)));
                    row.put("condition", e.getCondition() != null ? e.getCondition().name() : "GOOD");
                    return row;
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getDowntimeHistory() {
        return maintenanceRequestRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(r -> (r.getDowntimeMinutes() != null && r.getDowntimeMinutes() > 0)
                        || r.getStatus() == MaintenanceRequestStatus.IN_PROGRESS
                        || r.getStatus() == MaintenanceRequestStatus.COMPLETED)
                .map(r -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("requestCode", r.getRequestCode());
                    row.put("equipmentCode", r.getEquipment() != null ? r.getEquipment().getEquipmentCode() : "GENERAL");
                    row.put("equipmentName", r.getEquipment() != null ? r.getEquipment().getName() : r.getTitle());
                    row.put("maintenanceType", r.getMaintenanceType().name());
                    row.put("startedAt", r.getStartedAt());
                    row.put("completedAt", r.getCompletedAt());
                    row.put("downtimeMinutes", r.getDowntimeMinutes() != null ? r.getDowntimeMinutes() : 0L);
                    row.put("status", r.getStatus().name());
                    row.put("technician", r.getAssignedTechnicianName());
                    return row;
                })
                .collect(Collectors.toList());
    }

    private MaintenanceDtos.Response toResponse(MaintenanceRequest req) {
        MaintenanceDtos.Response dto = new MaintenanceDtos.Response();
        dto.setRequestId(req.getRequestId());
        dto.setRequestCode(req.getRequestCode());
        if (req.getEquipment() != null) {
            dto.setEquipmentId(req.getEquipment().getEquipmentId());
            dto.setEquipmentCode(req.getEquipment().getEquipmentCode());
            dto.setEquipmentName(req.getEquipment().getName());
        }
        if (req.getWard() != null) {
            dto.setWardId(req.getWard().getWardId());
            dto.setWardName(req.getWard().getName());
        }
        if (req.getRoom() != null) {
            dto.setRoomId(req.getRoom().getRoomId());
            dto.setRoomNumber(req.getRoom().getRoomNumber());
        }
        dto.setTitle(req.getTitle());
        dto.setProblemDescription(req.getProblemDescription());
        dto.setMaintenanceType(req.getMaintenanceType());
        dto.setPriority(req.getPriority());
        dto.setStatus(req.getStatus());
        if (req.getRequestedBy() != null) dto.setRequestedByUserId(req.getRequestedBy().getUserId());
        dto.setRequestedByName(req.getRequestedByName());
        if (req.getAssignedTo() != null) dto.setAssignedToUserId(req.getAssignedTo().getUserId());
        dto.setAssignedTechnicianName(req.getAssignedTechnicianName());
        dto.setScheduledDate(req.getScheduledDate());
        dto.setStartedAt(req.getStartedAt());
        dto.setCompletedAt(req.getCompletedAt());
        dto.setDowntimeMinutes(req.getDowntimeMinutes());
        dto.setPreventiveIntervalDays(req.getPreventiveIntervalDays());
        dto.setResolutionNotes(req.getResolutionNotes());
        dto.setCreatedAt(req.getCreatedAt());
        dto.setUpdatedAt(req.getUpdatedAt());
        return dto;
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }
}
