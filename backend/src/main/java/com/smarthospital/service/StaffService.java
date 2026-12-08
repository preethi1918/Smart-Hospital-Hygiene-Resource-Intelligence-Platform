package com.smarthospital.service;

import com.smarthospital.exception.DuplicateResourceException;
import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.RoleCode;
import com.smarthospital.model.enums.TaskStatus;
import com.smarthospital.model.enums.UserStatus;
import com.smarthospital.repository.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class StaffService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final TaskRepository taskRepository;
    private final CleaningLogRepository cleaningLogRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public StaffService(UserRepository userRepository,
                        RoleRepository roleRepository,
                        TaskRepository taskRepository,
                        CleaningLogRepository cleaningLogRepository,
                        AuditLogRepository auditLogRepository,
                        PasswordEncoder passwordEncoder,
                        AuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.taskRepository = taskRepository;
        this.cleaningLogRepository = cleaningLogRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listStaff(RoleCode roleCode, UserStatus status, String department, String search) {
        String q = search != null ? search.trim().toLowerCase() : "";
        List<TaskStatus> activeStatuses = List.of(TaskStatus.PENDING, TaskStatus.ASSIGNED, TaskStatus.IN_PROGRESS, TaskStatus.OVERDUE);

        return userRepository.findAllByOrderByFirstNameAscLastNameAsc().stream()
                .filter(u -> roleCode == null || (u.getRole() != null && u.getRole().getRoleCode() == roleCode))
                .filter(u -> status == null || u.getStatus() == status)
                .filter(u -> department == null || department.isBlank()
                        || (u.getDepartment() != null && u.getDepartment().toLowerCase().contains(department.trim().toLowerCase())))
                .filter(u -> q.isEmpty() || matchesSearch(u, q))
                .map(u -> toStaffSummary(u, activeStatuses))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStaffProfileAndHistory(Long userId) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + userId));
        List<Task> tasks = taskRepository.findByAssignedTo_UserId(userId);
        List<CleaningLog> cleaningLogs = cleaningLogRepository.findByPerformedBy_UserId(userId);
        List<AuditLog> audits = auditLogRepository.findByUser_UserId(userId);

        Map<String, Object> res = toStaffSummary(u, List.of(TaskStatus.PENDING, TaskStatus.ASSIGNED, TaskStatus.IN_PROGRESS, TaskStatus.OVERDUE));
        res.put("recentTasks", tasks.stream().limit(25).map(t -> Map.of(
                "taskId", t.getTaskId(),
                "taskCode", t.getTaskCode(),
                "taskType", t.getTaskType().name(),
                "priority", t.getPriority().name(),
                "status", t.getStatus().name(),
                "locationName", t.getLocationName() != null ? t.getLocationName() : "Hospital Facility",
                "scheduledStartTime", t.getScheduledStartTime()
        )).collect(Collectors.toList()));
        res.put("recentCleaningLogsCount", cleaningLogs.size());
        res.put("recentAuditEventsCount", audits.size());
        res.put("recentActivities", audits.stream()
                .sorted(Comparator.comparing(AuditLog::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(20)
                .map(a -> Map.of(
                        "actionType", a.getActionType(),
                        "entityType", a.getEntityType(),
                        "entityId", a.getEntityId(),
                        "description", a.getDescription(),
                        "timestamp", a.getCreatedAt()
                )).collect(Collectors.toList()));
        return res;
    }

    @Transactional
    public Map<String, Object> registerStaff(Map<String, String> payload) {
        String email = required(payload.get("email"), "Email is required").toLowerCase();
        String empId = required(payload.get("employeeId"), "Employee ID is required");
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Email already exists: " + email);
        }
        if (userRepository.existsByEmployeeId(empId)) {
            throw new DuplicateResourceException("Employee ID already exists: " + empId);
        }

        String roleStr = required(payload.get("roleCode"), "Role code is required").toUpperCase();
        RoleCode roleCode = RoleCode.valueOf(roleStr);
        Role role = roleRepository.findByRoleCode(roleCode)
                .orElseGet(() -> roleRepository.save(new Role(roleCode, roleCode.name().replace('_', ' '), "Hospital role")));

        User u = new User();
        u.setEmployeeId(empId);
        u.setEmail(email);
        String rawPass = payload.getOrDefault("password", "Staff@123456");
        u.setPasswordHash(passwordEncoder.encode(rawPass.isBlank() ? "Staff@123456" : rawPass));
        u.setFirstName(required(payload.get("firstName"), "First name is required"));
        u.setLastName(required(payload.get("lastName"), "Last name is required"));
        u.setDepartment(payload.getOrDefault("department", "Clinical Operations"));
        u.setPhoneNumber(payload.getOrDefault("phoneNumber", "+91-44-2819-0199"));
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);

        User saved = userRepository.save(u);
        auditService.logStateChange("STAFF_REGISTERED", "USER", saved.getEmployeeId(), null,
                Map.of("email", saved.getEmail(), "role", roleCode.name()),
                "Registered staff member " + saved.getFullName() + " (" + roleCode.name() + ")");
        return toStaffSummary(saved, List.of(TaskStatus.PENDING, TaskStatus.ASSIGNED, TaskStatus.IN_PROGRESS, TaskStatus.OVERDUE));
    }

    @Transactional
    public Map<String, Object> updateStaffStatus(Long userId, UserStatus status) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + userId));
        UserStatus prev = u.getStatus();
        u.setStatus(status);
        User saved = userRepository.save(u);
        auditService.logStateChange("STAFF_STATUS_CHANGED", "USER", saved.getEmployeeId(),
                Map.of("status", prev.name()), Map.of("status", status.name()),
                "Updated status for " + saved.getFullName() + " to " + status.name());
        return toStaffSummary(saved, List.of(TaskStatus.PENDING, TaskStatus.ASSIGNED, TaskStatus.IN_PROGRESS, TaskStatus.OVERDUE));
    }

    @Transactional
    public Map<String, Object> updateStaffRole(Long userId, RoleCode roleCode) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + userId));
        String prevRole = u.getRole().getRoleCode().name();
        Role role = roleRepository.findByRoleCode(roleCode)
                .orElseGet(() -> roleRepository.save(new Role(roleCode, roleCode.name().replace('_', ' '), "Hospital role")));
        u.setRole(role);
        User saved = userRepository.save(u);
        auditService.logStateChange("STAFF_ROLE_CHANGED", "USER", saved.getEmployeeId(),
                Map.of("role", prevRole), Map.of("role", roleCode.name()),
                "Updated role for " + saved.getFullName() + " to " + roleCode.name());
        return toStaffSummary(saved, List.of(TaskStatus.PENDING, TaskStatus.ASSIGNED, TaskStatus.IN_PROGRESS, TaskStatus.OVERDUE));
    }

    private Map<String, Object> toStaffSummary(User u, List<TaskStatus> activeStatuses) {
        List<Task> allTasks = taskRepository.findByAssignedTo_UserId(u.getUserId());
        long activeCount = allTasks.stream().filter(t -> activeStatuses.contains(t.getStatus())).count();
        long completedCount = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED || t.getStatus() == TaskStatus.VERIFIED).count();
        long overdueCount = allTasks.stream().filter(t -> t.getStatus() == TaskStatus.OVERDUE).count();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", u.getUserId());
        m.put("employeeId", u.getEmployeeId());
        m.put("firstName", u.getFirstName());
        m.put("lastName", u.getLastName());
        m.put("fullName", u.getFullName());
        m.put("email", u.getEmail());
        m.put("department", u.getDepartment());
        m.put("phoneNumber", u.getPhoneNumber());
        m.put("roleCode", u.getRole() != null ? u.getRole().getRoleCode().name() : null);
        m.put("roleName", u.getRole() != null ? u.getRole().getRoleName() : null);
        m.put("status", u.getStatus().name());
        m.put("lastLoginAt", u.getLastLoginAt());
        m.put("activeTaskCount", activeCount);
        m.put("completedTaskCount", completedCount);
        m.put("overdueTaskCount", overdueCount);
        return m;
    }

    private boolean matchesSearch(User u, String q) {
        return (u.getFullName() != null && u.getFullName().toLowerCase().contains(q))
                || (u.getEmail() != null && u.getEmail().toLowerCase().contains(q))
                || (u.getEmployeeId() != null && u.getEmployeeId().toLowerCase().contains(q))
                || (u.getDepartment() != null && u.getDepartment().toLowerCase().contains(q));
    }

    private String required(String v, String msg) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException(msg);
        return v.trim();
    }
}
