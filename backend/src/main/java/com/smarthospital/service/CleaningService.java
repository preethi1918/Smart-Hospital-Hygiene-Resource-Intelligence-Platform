package com.smarthospital.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthospital.dto.*;
import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CleaningService {

    private final TaskRepository taskRepository;
    private final CleaningLogRepository cleaningLogRepository;
    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;

    @Autowired(required = false)
    private CleaningChecklistRepository checklistRepository;
    @Autowired(required = false)
    private CleaningScheduleRepository scheduleRepository;
    @Autowired(required = false)
    private WardRepository wardRepository;
    @Autowired(required = false)
    private AuditService auditService;
    @Autowired(required = false)
    private ObjectMapper objectMapper;

    public CleaningService(TaskRepository taskRepository,
                           CleaningLogRepository cleaningLogRepository,
                           UserRepository userRepository,
                           RoomRepository roomRepository,
                           BedRepository bedRepository) {
        this.taskRepository = taskRepository;
        this.cleaningLogRepository = cleaningLogRepository;
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
    }

    private String getCurrentStaffName() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !auth.getName().equals("anonymousUser")) {
            String principal = auth.getName();
            Optional<User> userOpt = userRepository.findByEmail(principal);
            if (userOpt.isPresent()) {
                User u = userOpt.get();
                return u.getFirstName() + " " + u.getLastName() + " (" + u.getDepartment() + ")";
            }
            return principal;
        }
        return "Sanitation Specialist (Authorized Staff)";
    }

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !auth.getName().equals("anonymousUser")) {
            return userRepository.findByEmail(auth.getName()).orElse(null);
        }
        return null;
    }

    @Transactional
    public void updateOverdueTasks() {
        List<Task> overdueCandidates = taskRepository.findByScheduledStartTimeBeforeAndStatusIn(
                LocalDateTime.now(),
                List.of(TaskStatus.PENDING, TaskStatus.IN_PROGRESS)
        );
        for (Task t : overdueCandidates) {
            t.setStatus(TaskStatus.OVERDUE);
            taskRepository.save(t);
        }
    }

    @Transactional
    public List<CleaningTaskResponse> getAllTasks(CleaningLocationType locationType, TaskStatus status) {
        updateOverdueTasks();
        List<Task> tasks;
        if (status != null && locationType != null) {
            tasks = taskRepository.findByStatusOrderByScheduledStartTimeDesc(status).stream()
                    .filter(t -> t.getLocationType() == locationType)
                    .collect(Collectors.toList());
        } else if (status != null) {
            tasks = taskRepository.findByStatusOrderByScheduledStartTimeDesc(status);
        } else if (locationType != null) {
            tasks = taskRepository.findByLocationType(locationType);
        } else {
            tasks = taskRepository.findAllByOrderByScheduledStartTimeDesc();
        }
        return tasks.stream().map(this::toTaskResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public CleaningTaskResponse getTaskById(Long id) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cleaning task not found with ID: " + id));
        return toTaskResponse(task);
    }

    @Transactional
    public CleaningTaskResponse createTask(CleaningTaskRequest req) {
        Task task = new Task();
        String generatedCode = "TASK-CLN-" + System.currentTimeMillis() % 1000000;
        task.setTaskCode(generatedCode);
        task.setLocationName(req.getLocationName().trim());
        task.setLocationType(req.getLocationType() != null ? req.getLocationType() : CleaningLocationType.ROOM);
        task.setTaskType(req.getTaskType() != null ? req.getTaskType() : TaskType.TERMINAL_ROOM_CLEAN);
        task.setPriority(req.getPriority() != null ? req.getPriority() : TaskPriority.ROUTINE);
        task.setStatus(TaskStatus.PENDING);

        // QR Code mapping
        if (req.getTargetQrCode() != null && !req.getTargetQrCode().trim().isEmpty()) {
            task.setTargetQrCode(req.getTargetQrCode().trim().toUpperCase());
        } else {
            // Auto generate QR code identifier based on location type
            task.setTargetQrCode(generateDefaultQr(task.getLocationType(), task.getLocationName()));
        }

        // Link with Room or Bed if match found
        linkTargetEntities(task);

        // Staff assignment
        if (req.getAssignedToUserId() != null) {
            userRepository.findById(req.getAssignedToUserId()).ifPresent(u -> {
                task.setAssignedTo(u);
                task.setAssignedStaffName(u.getFirstName() + " " + u.getLastName());
            });
        }
        if (task.getAssignedStaffName() == null || task.getAssignedStaffName().isBlank()) {
            if (req.getAssignedStaffName() != null && !req.getAssignedStaffName().isBlank()) {
                task.setAssignedStaffName(req.getAssignedStaffName().trim());
            } else {
                task.setAssignedStaffName(getCurrentStaffName());
            }
        }

        task.setAssignedBy(getCurrentUser());
        task.setScheduledStartTime(req.getScheduledStartTime() != null ? req.getScheduledStartTime() : LocalDateTime.now().plusHours(1));
        task.setSpecialInstructions(req.getSpecialInstructions());
        task.setNotes(req.getNotes());

        Task saved = taskRepository.save(task);
        return toTaskResponse(saved);
    }

    @Transactional
    public CleaningTaskResponse updateTask(Long id, CleaningTaskRequest req) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cleaning task not found with ID: " + id));

        if (req.getLocationName() != null) task.setLocationName(req.getLocationName().trim());
        if (req.getLocationType() != null) task.setLocationType(req.getLocationType());
        if (req.getTaskType() != null) task.setTaskType(req.getTaskType());
        if (req.getPriority() != null) task.setPriority(req.getPriority());
        if (req.getTargetQrCode() != null) task.setTargetQrCode(req.getTargetQrCode().trim().toUpperCase());
        if (req.getScheduledStartTime() != null) task.setScheduledStartTime(req.getScheduledStartTime());
        if (req.getSpecialInstructions() != null) task.setSpecialInstructions(req.getSpecialInstructions());
        if (req.getNotes() != null) task.setNotes(req.getNotes());
        if (req.getAssignedStaffName() != null) task.setAssignedStaffName(req.getAssignedStaffName());

        linkTargetEntities(task);

        Task saved = taskRepository.save(task);
        return toTaskResponse(saved);
    }

    @Transactional
    public CleaningTaskResponse startTask(Long id) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cleaning task not found with ID: " + id));

        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setActualStartTime(LocalDateTime.now());
        if (task.getAssignedStaffName() == null || task.getAssignedStaffName().isBlank()) {
            task.setAssignedStaffName(getCurrentStaffName());
        }

        Task saved = taskRepository.save(task);
        return toTaskResponse(saved);
    }

    @Transactional
    public CleaningTaskResponse completeTask(Long id, String notes, String disinfectant, String cleaningMethodStr) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cleaning task not found with ID: " + id));

        LocalDateTime now = LocalDateTime.now();
        String currentStaff = getCurrentStaffName();

        task.setStatus(TaskStatus.COMPLETED);
        task.setActualEndTime(now);
        if (task.getActualStartTime() == null) {
            task.setActualStartTime(now.minusMinutes(25));
        }
        task.setCompletedByStaffName(currentStaff);
        if (notes != null && !notes.isBlank()) {
            task.setNotes((task.getNotes() != null && !task.getNotes().isBlank() ? task.getNotes() + "\n" : "") + notes);
        }

        // Update target resource readiness / hygiene state
        updateTargetResourceAfterClean(task);

        // Record Cleaning History Log (Audit Trail)
        recordCleaningHistoryLog(task, currentStaff, notes, disinfectant, cleaningMethodStr, task.getTargetQrCode(), now);

        Task saved = taskRepository.save(task);
        return toTaskResponse(saved);
    }

    @Transactional
    public CleaningTaskResponse completeTaskViaQr(CompleteTaskQrRequest req) {
        String qr = req.getQrCode() != null ? req.getQrCode().trim().toUpperCase() : "";
        if (qr.isEmpty()) {
            throw new IllegalArgumentException("QR Code is required to complete task via QR workflow");
        }

        LocalDateTime now = LocalDateTime.now();
        String currentStaff = getCurrentStaffName();

        // 1. Locate existing active or pending task for this QR code
        Task targetTask = null;
        if (req.getTaskId() != null) {
            targetTask = taskRepository.findById(req.getTaskId()).orElse(null);
        }

        if (targetTask == null) {
            List<Task> openTasks = taskRepository.findByTargetQrCodeAndStatusIn(
                    qr, List.of(TaskStatus.PENDING, TaskStatus.IN_PROGRESS, TaskStatus.OVERDUE)
            );
            if (!openTasks.isEmpty()) {
                targetTask = openTasks.get(0);
            }
        }

        // 2. If no existing active task, create an immediate on-demand cleaning task for this resource
        if (targetTask == null) {
            targetTask = new Task();
            targetTask.setTaskCode("TASK-QR-" + System.currentTimeMillis() % 1000000);
            targetTask.setTargetQrCode(qr);
            targetTask.setScheduledStartTime(now);
            targetTask.setActualStartTime(now.minusMinutes(15));
            targetTask.setPriority(TaskPriority.ROUTINE);
            targetTask.setAssignedStaffName(currentStaff);
            targetTask.setAssignedBy(getCurrentUser());

            // Infer location name & type from QR code
            inferLocationFromQr(targetTask, qr);
        }

        // 3. Mark task completed and record staff + time
        targetTask.setStatus(TaskStatus.COMPLETED);
        targetTask.setActualEndTime(now);
        if (targetTask.getActualStartTime() == null) {
            targetTask.setActualStartTime(now.minusMinutes(20));
        }
        targetTask.setCompletedByStaffName(currentStaff);

        String combinedNotes = "Completed via QR Scan [" + qr + "] by " + currentStaff + " at " +
                now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        if (req.getNotes() != null && !req.getNotes().isBlank()) {
            combinedNotes += " | Notes: " + req.getNotes().trim();
        }
        targetTask.setNotes((targetTask.getNotes() != null && !targetTask.getNotes().isBlank() ? targetTask.getNotes() + "\n" : "") + combinedNotes);

        // Update target resource readiness / hygiene state
        updateTargetResourceAfterClean(targetTask);

        // 4. Create Cleaning History audit entry
        recordCleaningHistoryLog(targetTask, currentStaff, combinedNotes, req.getDisinfectantUsed(), req.getCleaningMethod(), qr, now);

        Task saved = taskRepository.save(targetTask);
        return toTaskResponse(saved);
    }

    @Transactional
    public CleaningTaskResponse verifyTask(Long id, String notes, BigDecimal postHygieneScore) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cleaning task not found with ID: " + id));

        String verifier = getCurrentStaffName();
        task.setStatus(TaskStatus.VERIFIED);
        task.setVerifiedByStaffName(verifier);
        if (notes != null && !notes.isBlank()) {
            task.setNotes((task.getNotes() != null ? task.getNotes() + "\n" : "") + "[VERIFICATION] " + notes);
        }

        // Update latest cleaning log if exists
        List<CleaningLog> logs = cleaningLogRepository.findByQrScannedTokenOrderByCompletedAtDesc(task.getTargetQrCode());
        if (!logs.isEmpty()) {
            CleaningLog latestLog = logs.get(0);
            latestLog.setVerifiedByStaffName(verifier);
            if (postHygieneScore != null) {
                latestLog.setHygieneScorePostClean(postHygieneScore);
            } else {
                latestLog.setHygieneScorePostClean(new BigDecimal("98.50"));
            }
            cleaningLogRepository.save(latestLog);
        }

        Task saved = taskRepository.save(task);
        return toTaskResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CleaningLogResponse> getCleaningHistory(CleaningLocationType locationType, String qrCode) {
        List<CleaningLog> logs;
        if (qrCode != null && !qrCode.isBlank()) {
            logs = cleaningLogRepository.findByQrScannedTokenOrderByCompletedAtDesc(qrCode.trim().toUpperCase());
        } else if (locationType != null) {
            logs = cleaningLogRepository.findByLocationTypeOrderByCompletedAtDesc(locationType);
        } else {
            logs = cleaningLogRepository.findAllByOrderByCompletedAtDesc();
        }
        return logs.stream().map(this::toLogResponse).collect(Collectors.toList());
    }

    @Transactional
    public CleaningStatsResponse getCleaningStats() {
        updateOverdueTasks();
        List<Task> allTasks = taskRepository.findAll();
        long totalTasks = allTasks.size();
        long pending = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.PENDING).count();
        long inProgress = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS).count();
        long completed = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        long overdue = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.OVERDUE).count();
        long verified = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.VERIFIED).count();
        long totalLogs = cleaningLogRepository.count();

        Map<String, Long> tasksByLocation = new LinkedHashMap<>();
        for (CleaningLocationType type : CleaningLocationType.values()) {
            long count = allTasks.stream().filter(t -> t.getLocationType() == type).count();
            tasksByLocation.put(type.name(), count);
        }

        return new CleaningStatsResponse(totalTasks, pending, inProgress, completed, overdue, verified, totalLogs, tasksByLocation);
    }

    // Helper: Build CleaningLog entry
    private void recordCleaningHistoryLog(Task task, String staffName, String notes, String disinfectant,
                                         String cleaningMethodStr, String qrToken, LocalDateTime completedAt) {
        CleaningLog log = new CleaningLog();
        log.setTask(task);
        log.setLocationName(task.getLocationName());
        log.setLocationType(task.getLocationType() != null ? task.getLocationType() : CleaningLocationType.ROOM);
        log.setPerformedByStaffName(staffName);
        log.setPerformedBy(getCurrentUser());
        log.setStartedAt(task.getActualStartTime() != null ? task.getActualStartTime() : completedAt.minusMinutes(20));
        log.setCompletedAt(completedAt);
        log.setQrScannedToken(qrToken != null ? qrToken : (task.getTargetQrCode() != null ? task.getTargetQrCode() : "N/A"));
        log.setDisinfectantUsed(disinfectant != null && !disinfectant.isBlank() ? disinfectant : "Hospital-Grade Quaternary Disinfectant (Virex II 256)");

        CleaningMethod method = CleaningMethod.SURFACE_CHEMICAL_WIPE;
        if (cleaningMethodStr != null) {
            try {
                method = CleaningMethod.valueOf(cleaningMethodStr.toUpperCase());
            } catch (Exception ignored) {}
        }
        log.setCleaningMethod(method);
        log.setHygieneScorePostClean(new BigDecimal("97.50"));
        log.setStatus("COMPLETED");
        log.setNotes(notes != null ? notes : task.getNotes());

        if (task.getTargetRoom() != null) log.setRoom(task.getTargetRoom());
        if (task.getTargetBed() != null) log.setBed(task.getTargetBed());

        cleaningLogRepository.save(log);
    }

    private void updateTargetResourceAfterClean(Task task) {
        if (task.getTargetRoom() != null) {
            Room room = task.getTargetRoom();
            room.setReadinessStatus(ReadinessStatus.READY_FOR_USE);
            room.setLastCleanedAt(LocalDateTime.now());
            roomRepository.save(room);
        } else if (task.getLocationType() == CleaningLocationType.ROOM && task.getTargetQrCode() != null) {
            roomRepository.findByQrCodeIdentifier(task.getTargetQrCode()).ifPresent(room -> {
                room.setReadinessStatus(ReadinessStatus.READY_FOR_USE);
                room.setLastCleanedAt(LocalDateTime.now());
                roomRepository.save(room);
            });
        }

        if (task.getTargetBed() != null) {
            Bed bed = task.getTargetBed();
            bed.setOperationalStatus(OperationalStatus.VACANT_CLEAN);
            bed.setLastBedsheetChangeAt(LocalDateTime.now());
            bedRepository.save(bed);
        } else if (task.getLocationType() == CleaningLocationType.BED && task.getTargetQrCode() != null) {
            bedRepository.findByQrCodeIdentifier(task.getTargetQrCode()).ifPresent(bed -> {
                bed.setOperationalStatus(OperationalStatus.VACANT_CLEAN);
                bed.setLastBedsheetChangeAt(LocalDateTime.now());
                bedRepository.save(bed);
            });
        }
    }

    private void linkTargetEntities(Task task) {
        if (task.getTargetQrCode() != null && !task.getTargetQrCode().isBlank()) {
            roomRepository.findByQrCodeIdentifier(task.getTargetQrCode()).ifPresent(r -> {
                task.setTargetRoom(r);
                if (task.getLocationName() == null || task.getLocationName().isBlank()) {
                    task.setLocationName("Room " + r.getRoomNumber() + " (" + (r.getWard() != null ? r.getWard().getName() : "") + ")");
                }
            });
            bedRepository.findByQrCodeIdentifier(task.getTargetQrCode()).ifPresent(b -> {
                task.setTargetBed(b);
                if (task.getLocationName() == null || task.getLocationName().isBlank()) {
                    task.setLocationName("Bed " + b.getBedNumber() + (b.getRoom() != null ? " - Room " + b.getRoom().getRoomNumber() : ""));
                }
            });
        }
    }

    private void inferLocationFromQr(Task task, String qr) {
        if (qr.startsWith("ROOM-")) {
            task.setLocationType(CleaningLocationType.ROOM);
            task.setTaskType(TaskType.TERMINAL_ROOM_CLEAN);
            roomRepository.findByQrCodeIdentifier(qr).ifPresentOrElse(
                    r -> {
                        task.setTargetRoom(r);
                        task.setLocationName("Room " + r.getRoomNumber() + " (" + (r.getWard() != null ? r.getWard().getName() : "General Ward") + ")");
                    },
                    () -> task.setLocationName("Hospital Room [" + qr + "]")
            );
        } else if (qr.startsWith("BED-")) {
            task.setLocationType(CleaningLocationType.BED);
            task.setTaskType(TaskType.BED_DISINFECTION);
            bedRepository.findByQrCodeIdentifier(qr).ifPresentOrElse(
                    b -> {
                        task.setTargetBed(b);
                        task.setLocationName("Bed " + b.getBedNumber() + (b.getRoom() != null ? " - Room " + b.getRoom().getRoomNumber() : ""));
                    },
                    () -> task.setLocationName("Hospital Bed [" + qr + "]")
            );
        } else if (qr.startsWith("TOILET-")) {
            task.setLocationType(CleaningLocationType.TOILET);
            task.setTaskType(TaskType.TOILET_DEEP_CLEAN);
            task.setLocationName("Restroom Facility [" + qr + "]");
        } else if (qr.startsWith("CORR-")) {
            task.setLocationType(CleaningLocationType.CORRIDOR);
            task.setTaskType(TaskType.CORRIDOR_SANITY_MOP);
            task.setLocationName("Main Corridor Passageway [" + qr + "]");
        } else if (qr.startsWith("WAIT-")) {
            task.setLocationType(CleaningLocationType.WAITING_AREA);
            task.setTaskType(TaskType.WAITING_AREA_SANITATION);
            task.setLocationName("Public Waiting Lounge [" + qr + "]");
        } else if (qr.startsWith("HWASH-")) {
            task.setLocationType(CleaningLocationType.HANDWASH_STATION);
            task.setTaskType(TaskType.HANDWASH_STATION_SERVICE);
            task.setLocationName("Hygiene Handwash Station [" + qr + "]");
        } else {
            task.setLocationType(CleaningLocationType.ROOM);
            task.setTaskType(TaskType.TERMINAL_ROOM_CLEAN);
            task.setLocationName("Hospital Area [" + qr + "]");
        }
    }

    private String generateDefaultQr(CleaningLocationType type, String locName) {
        String base = locName.replaceAll("[^a-zA-Z0-9]", "").toUpperCase();
        if (base.length() > 6) base = base.substring(0, 6);
        return switch (type) {
            case ROOM -> "ROOM-" + (base.isEmpty() ? "101" : base);
            case BED -> "BED-" + (base.isEmpty() ? "101" : base);
            case TOILET -> "TOILET-" + (base.isEmpty() ? "G01" : base);
            case CORRIDOR -> "CORR-" + (base.isEmpty() ? "C1" : base);
            case WAITING_AREA -> "WAIT-" + (base.isEmpty() ? "W1" : base);
            case HANDWASH_STATION -> "HWASH-" + (base.isEmpty() ? "H1" : base);
        };
    }

    public CleaningTaskResponse toTaskResponse(Task task) {
        CleaningTaskResponse res = new CleaningTaskResponse();
        res.setTaskId(task.getTaskId());
        res.setTaskCode(task.getTaskCode());
        res.setLocation(task.getLocationName() != null ? task.getLocationName() :
                (task.getTargetRoom() != null ? "Room " + task.getTargetRoom().getRoomNumber() : "General Hospital Facility"));
        res.setLocationType(task.getLocationType() != null ? task.getLocationType() : CleaningLocationType.ROOM);
        res.setTargetQrCode(task.getTargetQrCode());
        res.setTaskType(task.getTaskType());
        res.setPriority(task.getPriority());
        res.setAssignedStaff(task.getAssignedStaffName() != null && !task.getAssignedStaffName().isBlank() ?
                task.getAssignedStaffName() :
                (task.getAssignedTo() != null ? task.getAssignedTo().getFirstName() + " " + task.getAssignedTo().getLastName() : "Unassigned Staff"));
        res.setScheduledTime(task.getScheduledStartTime());
        res.setCompletedTime(task.getActualEndTime());
        res.setStatus(task.getStatus());
        res.setNotes(task.getNotes());
        res.setCompletedByStaff(task.getCompletedByStaffName());
        res.setVerifiedByStaff(task.getVerifiedByStaffName());
        res.setCreatedAt(task.getCreatedAt());
        res.setUpdatedAt(task.getUpdatedAt());
        return res;
    }

    public CleaningLogResponse toLogResponse(CleaningLog log) {
        CleaningLogResponse res = new CleaningLogResponse();
        res.setCleaningLogId(log.getCleaningLogId());
        if (log.getTask() != null) {
            res.setTaskId(log.getTask().getTaskId());
            res.setTaskCode(log.getTask().getTaskCode());
        }
        res.setLocationName(log.getLocationName() != null ? log.getLocationName() :
                (log.getRoom() != null ? "Room " + log.getRoom().getRoomNumber() : "Hospital Zone"));
        res.setLocationType(log.getLocationType() != null ? log.getLocationType() : CleaningLocationType.ROOM);
        res.setPerformedByStaff(log.getPerformedByStaffName() != null ? log.getPerformedByStaffName() :
                (log.getPerformedBy() != null ? log.getPerformedBy().getFirstName() + " " + log.getPerformedBy().getLastName() : "Hospital Sanitation Specialist"));
        res.setVerifiedByStaff(log.getVerifiedByStaffName() != null ? log.getVerifiedByStaffName() :
                (log.getVerifiedBy() != null ? log.getVerifiedBy().getFirstName() + " " + log.getVerifiedBy().getLastName() : null));
        res.setCleaningMethod(log.getCleaningMethod());
        res.setDisinfectantUsed(log.getDisinfectantUsed());
        res.setQrScannedToken(log.getQrScannedToken());
        res.setHygieneScorePostClean(log.getHygieneScorePostClean());
        res.setStatus(log.getStatus());
        res.setNotes(log.getNotes());
        res.setStartedAt(log.getStartedAt());
        res.setCompletedAt(log.getCompletedAt());
        res.setCreatedAt(log.getCreatedAt());
        return res;
    }

    // --- Structured Cleaning Checklists ---

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listChecklists(Long taskId, Long roomId) {
        if (checklistRepository == null) return List.of();
        List<CleaningChecklist> list;
        if (taskId != null) {
            list = checklistRepository.findFirstByTask_TaskIdOrderByCreatedAtDesc(taskId)
                    .map(List::of).orElse(List.of());
        } else if (roomId != null) {
            list = checklistRepository.findByRoom_RoomIdOrderByCreatedAtDesc(roomId);
        } else {
            list = checklistRepository.findAllByOrderByCreatedAtDesc();
        }
        return list.stream().map(this::toChecklistDto).collect(Collectors.toList());
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> saveChecklist(Map<String, Object> body) {
        CleaningChecklist chk = new CleaningChecklist();
        chk.setChecklistCode("CHK-" + (System.currentTimeMillis() % 1000000));
        chk.setChecklistName(body.get("checklistName") != null ? body.get("checklistName").toString() : "Hygiene Verification Checklist");

        if (body.get("taskId") != null && !body.get("taskId").toString().isBlank()) {
            Long tid = Long.valueOf(body.get("taskId").toString());
            Task t = taskRepository.findById(tid).orElseThrow(() -> new ResourceNotFoundException("Task not found: " + tid));
            chk.setTask(t);
            if (t.getTargetRoom() != null) chk.setRoom(t.getTargetRoom());
        }
        if (chk.getRoom() == null && body.get("roomId") != null && !body.get("roomId").toString().isBlank()) {
            Long rid = Long.valueOf(body.get("roomId").toString());
            chk.setRoom(roomRepository.findById(rid).orElseThrow(() -> new ResourceNotFoundException("Room not found: " + rid)));
        }

        List<Map<String, Object>> items = new ArrayList<>();
        if (body.get("items") instanceof List<?> rawList) {
            for (Object o : rawList) {
                if (o instanceof Map<?, ?> m) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("key", m.get("key") != null ? m.get("key").toString() : UUID.randomUUID().toString());
                    item.put("label", m.get("label") != null ? m.get("label").toString() : "Inspection check");
                    item.put("required", m.get("required") == null || Boolean.parseBoolean(m.get("required").toString()));
                    item.put("checked", Boolean.parseBoolean(String.valueOf(m.get("checked"))));
                    items.add(item);
                }
            }
        }
        int total = items.size();
        int done = (int) items.stream().filter(i -> Boolean.TRUE.equals(i.get("checked"))).count();
        boolean allRequired = items.stream()
                .filter(i -> Boolean.TRUE.equals(i.get("required")))
                .allMatch(i -> Boolean.TRUE.equals(i.get("checked")));
        BigDecimal pct = total == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(Math.round((done * 10000.0) / total) / 100.0);

        String json = "[]";
        try {
            json = objectMapper != null ? objectMapper.writeValueAsString(items) : "[]";
        } catch (Exception ignored) {}

        chk.setItemsJson(json);
        chk.setTotalItems(total);
        chk.setCompletedItems(done);
        chk.setCompletionPercentage(pct);
        chk.setAllRequiredPassed(total > 0 && allRequired);
        chk.setNotes(body.get("notes") != null ? body.get("notes").toString() : null);

        CleaningChecklist saved = checklistRepository.save(chk);
        if (auditService != null) {
            auditService.logAction("CLEANING_CHECKLIST_SUBMITTED", "CLEANING_CHECKLIST", saved.getChecklistCode(),
                    "Submitted checklist " + saved.getChecklistName() + " (" + done + "/" + total + " passed)");
        }
        return toChecklistDto(saved);
    }

    @Transactional
    public Map<String, Object> verifyChecklist(Long checklistId, String notes) {
        CleaningChecklist chk = checklistRepository.findById(checklistId)
                .orElseThrow(() -> new ResourceNotFoundException("Checklist not found: " + checklistId));
        chk.setVerifiedBy(getCurrentUser());
        chk.setVerifiedAt(LocalDateTime.now());
        if (notes != null && !notes.isBlank()) chk.setNotes(notes);
        CleaningChecklist saved = checklistRepository.save(chk);
        if (auditService != null) {
            auditService.logAction("CLEANING_CHECKLIST_VERIFIED", "CLEANING_CHECKLIST", saved.getChecklistCode(),
                    "Verified cleaning checklist " + saved.getChecklistCode());
        }
        return toChecklistDto(saved);
    }

    // --- Recurring & Deep Cleaning Schedules ---

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listSchedules(Integer wardId, Boolean deepOnly, Boolean overdueOnly) {
        if (scheduleRepository == null) return List.of();
        LocalDateTime now = LocalDateTime.now();
        return scheduleRepository.findByActiveTrueOrderByNextDueAtAsc().stream()
                .filter(s -> wardId == null || (s.getWard() != null && s.getWard().getWardId().equals(wardId)))
                .filter(s -> !Boolean.TRUE.equals(deepOnly) || Boolean.TRUE.equals(s.getIsDeepCleaning()))
                .filter(s -> !Boolean.TRUE.equals(overdueOnly) || (s.getNextDueAt() != null && s.getNextDueAt().isBefore(now)))
                .map(s -> toScheduleDto(s, now))
                .collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> createSchedule(Map<String, Object> body) {
        CleaningSchedule s = new CleaningSchedule();
        s.setScheduleCode("SCH-" + (System.currentTimeMillis() % 1000000));
        s.setScheduleName(body.get("scheduleName") != null ? body.get("scheduleName").toString() : "Scheduled Sanitization Cycle");
        if (body.get("roomId") != null && !body.get("roomId").toString().isBlank()) {
            Room r = roomRepository.findById(Long.valueOf(body.get("roomId").toString()))
                    .orElseThrow(() -> new ResourceNotFoundException("Room not found"));
            s.setRoom(r);
            s.setWard(r.getWard());
        }
        if (s.getWard() == null && body.get("wardId") != null && !body.get("wardId").toString().isBlank() && wardRepository != null) {
            s.setWard(wardRepository.findById(Integer.valueOf(body.get("wardId").toString()))
                    .orElseThrow(() -> new ResourceNotFoundException("Ward not found")));
        }
        if (body.get("locationType") != null) {
            s.setLocationType(CleaningLocationType.valueOf(body.get("locationType").toString().toUpperCase()));
        }
        if (body.get("cleaningMethod") != null) {
            s.setCleaningMethod(CleaningMethod.valueOf(body.get("cleaningMethod").toString().toUpperCase()));
        }
        int freq = body.get("frequencyHours") != null ? Integer.parseInt(body.get("frequencyHours").toString()) : 12;
        s.setFrequencyHours(Math.max(1, freq));
        s.setIsDeepCleaning(Boolean.parseBoolean(String.valueOf(body.getOrDefault("isDeepCleaning", false))));
        s.setNextDueAt(body.get("nextDueAt") != null && !body.get("nextDueAt").toString().isBlank()
                ? LocalDateTime.parse(body.get("nextDueAt").toString())
                : LocalDateTime.now().plusHours(freq));
        if (body.get("assignedStaffId") != null && !body.get("assignedStaffId").toString().isBlank()) {
            s.setAssignedStaff(userRepository.findById(Long.valueOf(body.get("assignedStaffId").toString())).orElse(null));
        }
        CleaningSchedule saved = scheduleRepository.save(s);
        if (auditService != null) {
            auditService.logAction("CLEANING_SCHEDULE_CREATED", "CLEANING_SCHEDULE", saved.getScheduleCode(),
                    "Created recurring cleaning schedule: " + saved.getScheduleName());
        }
        return toScheduleDto(saved, LocalDateTime.now());
    }

    @Transactional
    public Map<String, Object> executeSchedule(Long scheduleId) {
        CleaningSchedule s = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found: " + scheduleId));
        LocalDateTime now = LocalDateTime.now();

        Task t = new Task();
        t.setTaskCode("TSK-SCH-" + (System.currentTimeMillis() % 100000));
        t.setTaskType(Boolean.TRUE.equals(s.getIsDeepCleaning()) ? TaskType.UVC_STERILIZATION_CYCLE : TaskType.TERMINAL_ROOM_CLEAN);
        t.setPriority(Boolean.TRUE.equals(s.getIsDeepCleaning()) ? TaskPriority.URGENT : TaskPriority.ROUTINE);
        t.setTargetRoom(s.getRoom());
        t.setTargetWard(s.getWard());
        t.setLocationType(s.getLocationType());
        t.setLocationName(s.getRoom() != null ? "Room " + s.getRoom().getRoomNumber()
                : (s.getWard() != null ? s.getWard().getName() : s.getScheduleName()));
        t.setTargetQrCode(s.getRoom() != null ? s.getRoom().getQrCodeIdentifier() : null);
        t.setAssignedTo(s.getAssignedStaff());
        t.setAssignedStaffName(s.getAssignedStaff() != null ? s.getAssignedStaff().getFullName() : getCurrentStaffName());
        t.setAssignedBy(getCurrentUser() != null ? getCurrentUser() : userRepository.findAll().get(0));
        t.setScheduledStartTime(now);
        t.setDeadlineAt(now.plusHours(2));
        t.setStatus(s.getAssignedStaff() != null ? TaskStatus.ASSIGNED : TaskStatus.PENDING);
        t.setSpecialInstructions("Generated from schedule " + s.getScheduleCode() + " (" + s.getCleaningMethod().name() + ")");
        Task savedTask = taskRepository.save(t);

        s.setLastExecutedAt(now);
        s.setNextDueAt(now.plusHours(s.getFrequencyHours() != null ? s.getFrequencyHours() : 12));
        scheduleRepository.save(s);

        if (auditService != null) {
            auditService.logAction("CLEANING_SCHEDULE_DISPATCHED", "CLEANING_SCHEDULE", s.getScheduleCode(),
                    "Dispatched cleaning task " + savedTask.getTaskCode() + " from schedule " + s.getScheduleName());
        }
        return Map.of("schedule", toScheduleDto(s, now), "generatedTask", toTaskResponse(savedTask));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> detectMissedCleanings() {
        LocalDateTime now = LocalDateTime.now();
        List<CleaningTaskResponse> overdueTasks = taskRepository.findAll().stream()
                .filter(t -> t.getStatus() == TaskStatus.OVERDUE || ((t.getStatus() == TaskStatus.PENDING
                        || t.getStatus() == TaskStatus.ASSIGNED || t.getStatus() == TaskStatus.IN_PROGRESS)
                        && ((t.getDeadlineAt() != null && t.getDeadlineAt().isBefore(now))
                        || (t.getScheduledStartTime() != null && t.getScheduledStartTime().plusHours(2).isBefore(now)))))
                .map(this::toTaskResponse)
                .collect(Collectors.toList());

        List<Map<String, Object>> overdueSchedules = scheduleRepository == null ? List.of()
                : scheduleRepository.findByActiveTrueAndNextDueAtBeforeOrderByNextDueAtAsc(now).stream()
                .map(s -> toScheduleDto(s, now))
                .collect(Collectors.toList());

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("overdueTasksCount", overdueTasks.size());
        res.put("overdueSchedulesCount", overdueSchedules.size());
        res.put("overdueTasks", overdueTasks);
        res.put("overdueSchedules", overdueSchedules);
        return res;
    }

    private Map<String, Object> toChecklistDto(CleaningChecklist chk) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("checklistId", chk.getChecklistId());
        m.put("checklistCode", chk.getChecklistCode());
        m.put("checklistName", chk.getChecklistName());
        m.put("taskId", chk.getTask() != null ? chk.getTask().getTaskId() : null);
        m.put("roomId", chk.getRoom() != null ? chk.getRoom().getRoomId() : null);
        m.put("roomNumber", chk.getRoom() != null ? chk.getRoom().getRoomNumber() : null);
        m.put("itemsJson", chk.getItemsJson());
        m.put("totalItems", chk.getTotalItems());
        m.put("completedItems", chk.getCompletedItems());
        m.put("completionPercentage", chk.getCompletionPercentage());
        m.put("allRequiredPassed", chk.getAllRequiredPassed());
        m.put("verifiedByName", chk.getVerifiedBy() != null ? chk.getVerifiedBy().getFullName() : null);
        m.put("verifiedAt", chk.getVerifiedAt());
        m.put("notes", chk.getNotes());
        m.put("createdAt", chk.getCreatedAt());
        return m;
    }

    private Map<String, Object> toScheduleDto(CleaningSchedule s, LocalDateTime now) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scheduleId", s.getScheduleId());
        m.put("scheduleCode", s.getScheduleCode());
        m.put("scheduleName", s.getScheduleName());
        m.put("roomId", s.getRoom() != null ? s.getRoom().getRoomId() : null);
        m.put("roomNumber", s.getRoom() != null ? s.getRoom().getRoomNumber() : null);
        m.put("wardId", s.getWard() != null ? s.getWard().getWardId() : null);
        m.put("wardName", s.getWard() != null ? s.getWard().getName() : null);
        m.put("locationType", s.getLocationType() != null ? s.getLocationType().name() : "ROOM");
        m.put("cleaningMethod", s.getCleaningMethod() != null ? s.getCleaningMethod().name() : "SURFACE_CHEMICAL_WIPE");
        m.put("frequencyHours", s.getFrequencyHours());
        m.put("isDeepCleaning", s.getIsDeepCleaning());
        m.put("assignedStaffName", s.getAssignedStaff() != null ? s.getAssignedStaff().getFullName() : "Pool Allocation");
        m.put("nextDueAt", s.getNextDueAt());
        m.put("lastExecutedAt", s.getLastExecutedAt());
        m.put("overdue", s.getNextDueAt() != null && s.getNextDueAt().isBefore(now));
        return m;
    }
}
