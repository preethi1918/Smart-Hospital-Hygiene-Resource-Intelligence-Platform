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

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class UnifiedTaskService {

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final EquipmentRepository equipmentRepository;
    private final AuditService auditService;

    public UnifiedTaskService(TaskRepository taskRepository,
                              UserRepository userRepository,
                              WardRepository wardRepository,
                              RoomRepository roomRepository,
                              BedRepository bedRepository,
                              EquipmentRepository equipmentRepository,
                              AuditService auditService) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.equipmentRepository = equipmentRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTasks(TaskType taskType, TaskPriority priority, TaskStatus status,
                                               Integer wardId, Long assignedToUserId, Boolean overdueOnly) {
        LocalDateTime now = LocalDateTime.now();
        return taskRepository.findAllByOrderByScheduledStartTimeDesc().stream()
                .filter(t -> taskType == null || t.getTaskType() == taskType)
                .filter(t -> priority == null || t.getPriority() == priority)
                .filter(t -> status == null || t.getStatus() == status)
                .filter(t -> wardId == null || (t.getTargetWard() != null && t.getTargetWard().getWardId().equals(wardId)))
                .filter(t -> assignedToUserId == null || (t.getAssignedTo() != null && t.getAssignedTo().getUserId().equals(assignedToUserId)))
                .filter(t -> !Boolean.TRUE.equals(overdueOnly) || isOverdue(t, now))
                .map(t -> toDto(t, now))
                .collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> createTask(Map<String, Object> body) {
        Task task = new Task();
        task.setTaskCode("TSK-" + (System.currentTimeMillis() % 1000000));
        task.setTaskType(body.get("taskType") != null
                ? TaskType.valueOf(body.get("taskType").toString().trim().toUpperCase())
                : TaskType.TERMINAL_ROOM_CLEAN);
        task.setPriority(body.get("priority") != null
                ? TaskPriority.valueOf(body.get("priority").toString().trim().toUpperCase())
                : TaskPriority.ROUTINE);

        User creator = resolveCurrentUser();
        if (creator == null) {
            creator = userRepository.findAll().stream().findFirst()
                    .orElseThrow(() -> new BadRequestException("No staff user available"));
        }
        task.setAssignedBy(creator);

        if (body.get("assignedToUserId") != null && !body.get("assignedToUserId").toString().isBlank()) {
            Long uid = Long.valueOf(body.get("assignedToUserId").toString());
            User assignee = userRepository.findById(uid)
                    .orElseThrow(() -> new ResourceNotFoundException("Staff not found: " + uid));
            task.setAssignedTo(assignee);
            task.setAssignedStaffName(assignee.getFullName());
            task.setStatus(TaskStatus.ASSIGNED);
        } else if (body.get("assignedStaffName") != null && !body.get("assignedStaffName").toString().isBlank()) {
            task.setAssignedStaffName(body.get("assignedStaffName").toString().trim());
            task.setStatus(TaskStatus.ASSIGNED);
        } else {
            task.setStatus(TaskStatus.PENDING);
        }

        if (body.get("wardId") != null && !body.get("wardId").toString().isBlank()) {
            Ward w = wardRepository.findById(Integer.valueOf(body.get("wardId").toString()))
                    .orElseThrow(() -> new ResourceNotFoundException("Ward not found"));
            task.setTargetWard(w);
        }
        if (body.get("roomId") != null && !body.get("roomId").toString().isBlank()) {
            Room r = roomRepository.findById(Long.valueOf(body.get("roomId").toString()))
                    .orElseThrow(() -> new ResourceNotFoundException("Room not found"));
            task.setTargetRoom(r);
            if (task.getTargetWard() == null) task.setTargetWard(r.getWard());
            task.setTargetQrCode(r.getQrCodeIdentifier());
        }
        if (body.get("bedId") != null && !body.get("bedId").toString().isBlank()) {
            Bed b = bedRepository.findById(Long.valueOf(body.get("bedId").toString()))
                    .orElseThrow(() -> new ResourceNotFoundException("Bed not found"));
            task.setTargetBed(b);
            if (task.getTargetRoom() == null) task.setTargetRoom(b.getRoom());
            if (task.getTargetWard() == null && b.getRoom() != null) task.setTargetWard(b.getRoom().getWard());
        }
        if (body.get("equipmentId") != null && !body.get("equipmentId").toString().isBlank()) {
            Equipment eq = equipmentRepository.findById(Long.valueOf(body.get("equipmentId").toString()))
                    .orElseThrow(() -> new ResourceNotFoundException("Equipment not found"));
            task.setTargetEquipment(eq);
        }

        LocalDateTime start = body.get("scheduledStartTime") != null && !body.get("scheduledStartTime").toString().isBlank()
                ? LocalDateTime.parse(body.get("scheduledStartTime").toString())
                : LocalDateTime.now();
        task.setScheduledStartTime(start);
        task.setDeadlineAt(body.get("deadlineAt") != null && !body.get("deadlineAt").toString().isBlank()
                ? LocalDateTime.parse(body.get("deadlineAt").toString())
                : start.plusHours(task.getPriority() == TaskPriority.STAT_EMERGENCY ? 1 : 3));

        task.setLocationName(body.get("locationName") != null ? body.get("locationName").toString()
                : (task.getTargetRoom() != null ? "Room " + task.getTargetRoom().getRoomNumber() : "Hospital Facility"));
        task.setSpecialInstructions(body.get("specialInstructions") != null ? body.get("specialInstructions").toString() : null);
        task.setNotes(body.get("notes") != null ? body.get("notes").toString() : null);

        Task saved = taskRepository.save(task);
        auditService.logStateChange("TASK_CREATED", "TASK", saved.getTaskCode(), null,
                Map.of("type", saved.getTaskType().name(), "priority", saved.getPriority().name(), "status", saved.getStatus().name()),
                "Created staff task " + saved.getTaskCode() + " (" + saved.getTaskType().name() + ")");
        return toDto(saved, LocalDateTime.now());
    }

    @Transactional
    public Map<String, Object> assignTask(Long id, Long userId, TaskPriority priority, LocalDateTime deadlineAt) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + id));
        if (userId != null) {
            User staff = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Staff not found: " + userId));
            task.setAssignedTo(staff);
            task.setAssignedStaffName(staff.getFullName());
            if (task.getStatus() == TaskStatus.PENDING) task.setStatus(TaskStatus.ASSIGNED);
        }
        if (priority != null) task.setPriority(priority);
        if (deadlineAt != null) task.setDeadlineAt(deadlineAt);
        Task saved = taskRepository.save(task);
        auditService.logAction("TASK_ASSIGNED", "TASK", saved.getTaskCode(),
                "Assigned task " + saved.getTaskCode() + " to " + saved.getAssignedStaffName());
        return toDto(saved, LocalDateTime.now());
    }

    @Transactional
    public Map<String, Object> updateStatus(Long id, TaskStatus newStatus, String notes) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + id));
        String prev = task.getStatus().name();
        task.setStatus(newStatus);
        User current = resolveCurrentUser();
        if (newStatus == TaskStatus.IN_PROGRESS && task.getActualStartTime() == null) {
            task.setActualStartTime(LocalDateTime.now());
        } else if (newStatus == TaskStatus.COMPLETED) {
            task.setActualEndTime(LocalDateTime.now());
            if (current != null) task.setCompletedByStaffName(current.getFullName());
        } else if (newStatus == TaskStatus.VERIFIED) {
            if (task.getActualEndTime() == null) task.setActualEndTime(LocalDateTime.now());
            if (current != null) task.setVerifiedByStaffName(current.getFullName());
        }
        if (notes != null && !notes.isBlank()) {
            task.setNotes(notes);
        }
        Task saved = taskRepository.save(task);
        auditService.logStateChange("TASK_STATUS_UPDATED", "TASK", saved.getTaskCode(),
                Map.of("status", prev), Map.of("status", newStatus.name()),
                "Task " + saved.getTaskCode() + " moved from " + prev + " to " + newStatus.name());
        return toDto(saved, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWorkloadSummary() {
        LocalDateTime now = LocalDateTime.now();
        List<Task> tasks = taskRepository.findAll();
        List<User> staffList = userRepository.findAllByOrderByFirstNameAscLastNameAsc();

        List<Map<String, Object>> byStaff = new ArrayList<>();
        for (User u : staffList) {
            List<Task> assigned = tasks.stream()
                    .filter(t -> t.getAssignedTo() != null && t.getAssignedTo().getUserId().equals(u.getUserId()))
                    .collect(Collectors.toList());
            long active = assigned.stream().filter(t -> t.getStatus() == TaskStatus.PENDING
                    || t.getStatus() == TaskStatus.ASSIGNED || t.getStatus() == TaskStatus.IN_PROGRESS).count();
            long completed = assigned.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED
                    || t.getStatus() == TaskStatus.VERIFIED).count();
            long overdue = assigned.stream().filter(t -> isOverdue(t, now)).count();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", u.getUserId());
            row.put("fullName", u.getFullName());
            row.put("roleCode", u.getRole().getRoleCode().name());
            row.put("department", u.getDepartment());
            row.put("activeTasks", active);
            row.put("completedTasks", completed);
            row.put("overdueTasks", overdue);
            row.put("workloadLevel", active >= 5 ? "HIGH" : (active >= 2 ? "BALANCED" : "LIGHT"));
            byStaff.add(row);
        }

        long totalOverdue = tasks.stream().filter(t -> isOverdue(t, now)).count();
        long pendingCount = tasks.stream().filter(t -> t.getStatus() == TaskStatus.PENDING || t.getStatus() == TaskStatus.ASSIGNED).count();
        long completedTotal = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.VERIFIED).count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalTasks", tasks.size());
        summary.put("pendingTasks", pendingCount);
        summary.put("inProgressTasks", tasks.stream().filter(t -> t.getStatus() == TaskStatus.IN_PROGRESS).count());
        summary.put("completedTasks", completedTotal);
        summary.put("overdueTasks", totalOverdue);
        summary.put("completionRate", tasks.isEmpty() ? 100.0 : Math.round((completedTotal * 1000.0) / tasks.size()) / 10.0);
        summary.put("staffWorkload", byStaff);
        return summary;
    }

    private boolean isOverdue(Task t, LocalDateTime now) {
        if (t.getStatus() == TaskStatus.OVERDUE) return true;
        if (t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.VERIFIED || t.getStatus() == TaskStatus.CANCELLED) {
            return false;
        }
        LocalDateTime cutoff = t.getDeadlineAt() != null ? t.getDeadlineAt()
                : (t.getScheduledStartTime() != null ? t.getScheduledStartTime().plusHours(2) : null);
        return cutoff != null && cutoff.isBefore(now);
    }

    private Map<String, Object> toDto(Task t, LocalDateTime now) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("taskId", t.getTaskId());
        m.put("taskCode", t.getTaskCode());
        m.put("taskType", t.getTaskType().name());
        m.put("priority", t.getPriority().name());
        m.put("status", t.getStatus().name());
        m.put("overdue", isOverdue(t, now));
        m.put("assignedToUserId", t.getAssignedTo() != null ? t.getAssignedTo().getUserId() : null);
        m.put("assignedStaffName", t.getAssignedStaffName() != null ? t.getAssignedStaffName()
                : (t.getAssignedTo() != null ? t.getAssignedTo().getFullName() : "Unassigned"));
        m.put("wardId", t.getTargetWard() != null ? t.getTargetWard().getWardId() : null);
        m.put("wardName", t.getTargetWard() != null ? t.getTargetWard().getName() : null);
        m.put("roomId", t.getTargetRoom() != null ? t.getTargetRoom().getRoomId() : null);
        m.put("roomNumber", t.getTargetRoom() != null ? t.getTargetRoom().getRoomNumber() : null);
        m.put("locationName", t.getLocationName());
        m.put("scheduledStartTime", t.getScheduledStartTime());
        m.put("deadlineAt", t.getDeadlineAt());
        m.put("actualStartTime", t.getActualStartTime());
        m.put("actualEndTime", t.getActualEndTime());
        m.put("completedByStaffName", t.getCompletedByStaffName());
        m.put("verifiedByStaffName", t.getVerifiedByStaffName());
        m.put("specialInstructions", t.getSpecialInstructions());
        m.put("notes", t.getNotes());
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
