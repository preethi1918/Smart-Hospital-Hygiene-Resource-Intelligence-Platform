package com.smarthospital.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthospital.dto.AuditLogResponse;
import com.smarthospital.model.AuditLog;
import com.smarthospital.model.User;
import com.smarthospital.repository.AuditLogRepository;
import com.smarthospital.repository.UserRepository;
import com.smarthospital.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AuditService {

    private static final Logger logger = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository,
                        UserRepository userRepository,
                        ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void logAction(String actionType, String entityType, String entityId, String description) {
        logStateChange(actionType, entityType, entityId, null, null, description);
    }

    @Transactional
    public void logStateChange(String actionType, String entityType, String entityId,
                               Object oldState, Object newState, String description) {
        try {
            AuditLog entry = new AuditLog();
            User actor = resolveCurrentUser();
            if (actor != null) {
                entry.setUser(actor);
                entry.setActorName(actor.getFullName() + " (" + actor.getRole().getRoleCode().name() + ")");
            } else {
                entry.setActorName(resolveActorNameFromSecurityContext());
            }
            entry.setActionType(actionType != null ? actionType : "SYSTEM_EVENT");
            entry.setEntityType(entityType != null ? entityType : "SYSTEM");
            entry.setEntityId(entityId != null ? entityId : "N/A");
            entry.setOldValues(toSafeJson(oldState));
            entry.setNewValues(toSafeJson(newState));
            entry.setDescription(truncate(description, 490));
            auditLogRepository.save(entry);
        } catch (Exception ex) {
            logger.warn("Audit logging non-fatal error for {}/{}: {}", entityType, entityId, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> queryAuditLogs(String entityType, String actionType, String search,
                                              LocalDate startDate, LocalDate endDate,
                                              int page, int size) {
        List<AuditLog> all = auditLogRepository.findAllByOrderByCreatedAtDesc();
        LocalDateTime startDt = startDate != null ? startDate.atStartOfDay() : null;
        LocalDateTime endDt = endDate != null ? endDate.plusDays(1).atStartOfDay() : null;
        String q = search != null ? search.trim().toLowerCase() : "";

        List<AuditLogResponse> filtered = all.stream()
                .filter(a -> entityType == null || entityType.isBlank() || "ALL".equalsIgnoreCase(entityType)
                        || entityType.equalsIgnoreCase(a.getEntityType()))
                .filter(a -> actionType == null || actionType.isBlank() || "ALL".equalsIgnoreCase(actionType)
                        || actionType.equalsIgnoreCase(a.getActionType()))
                .filter(a -> startDt == null || (a.getCreatedAt() != null && !a.getCreatedAt().isBefore(startDt)))
                .filter(a -> endDt == null || (a.getCreatedAt() != null && a.getCreatedAt().isBefore(endDt)))
                .filter(a -> q.isEmpty() || matchesSearch(a, q))
                .map(this::toResponse)
                .collect(Collectors.toList());

        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        int fromIndex = Math.min(safePage * safeSize, filtered.size());
        int toIndex = Math.min(fromIndex + safeSize, filtered.size());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", filtered.subList(fromIndex, toIndex));
        result.put("totalElements", filtered.size());
        result.put("page", safePage);
        result.put("size", safeSize);
        result.put("totalPages", (int) Math.ceil((double) filtered.size() / safeSize));
        return result;
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> getEntityHistory(String entityType, String entityId) {
        return auditLogRepository.findByEntityTypeAndEntityId(entityType, entityId).stream()
                .sorted(Comparator.comparing(AuditLog::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAuditStats() {
        List<AuditLog> all = auditLogRepository.findAll();
        LocalDateTime last24h = LocalDateTime.now().minusHours(24);
        long recentCount = all.stream()
                .filter(a -> a.getCreatedAt() != null && a.getCreatedAt().isAfter(last24h))
                .count();
        Map<String, Long> byEntity = all.stream()
                .collect(Collectors.groupingBy(a -> a.getEntityType() != null ? a.getEntityType() : "OTHER", Collectors.counting()));
        Map<String, Long> byAction = all.stream()
                .collect(Collectors.groupingBy(a -> a.getActionType() != null ? a.getActionType() : "EVENT", Collectors.counting()));

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalEntries", all.size());
        stats.put("last24HoursEntries", recentCount);
        stats.put("byEntityType", byEntity);
        stats.put("byActionType", byAction);
        return stats;
    }

    private boolean matchesSearch(AuditLog a, String q) {
        return containsIgnoreCase(a.getActorName(), q)
                || containsIgnoreCase(a.getActionType(), q)
                || containsIgnoreCase(a.getEntityType(), q)
                || containsIgnoreCase(a.getEntityId(), q)
                || containsIgnoreCase(a.getDescription(), q);
    }

    private boolean containsIgnoreCase(String value, String q) {
        return value != null && value.toLowerCase().contains(q);
    }

    private AuditLogResponse toResponse(AuditLog a) {
        AuditLogResponse dto = new AuditLogResponse();
        dto.setAuditId(a.getAuditId());
        if (a.getUser() != null) {
            dto.setUserId(a.getUser().getUserId());
            if (a.getActorName() == null || a.getActorName().isBlank()) {
                dto.setActorName(a.getUser().getFullName());
            } else {
                dto.setActorName(a.getActorName());
            }
        } else {
            dto.setActorName(a.getActorName() != null ? a.getActorName() : "Hospital System");
        }
        dto.setActionType(a.getActionType());
        dto.setEntityType(a.getEntityType());
        dto.setEntityId(a.getEntityId());
        dto.setDescription(a.getDescription());
        dto.setOldValues(a.getOldValues());
        dto.setNewValues(a.getNewValues());
        dto.setIpAddress(a.getIpAddress());
        dto.setCreatedAt(a.getCreatedAt());
        return dto;
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        Object principal = auth.getPrincipal();
        if (principal instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }

    private String resolveActorNameFromSecurityContext() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(String.valueOf(auth.getPrincipal()))) {
            return "Automated System";
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof UserPrincipal up) {
            return up.getFirstName() + " " + up.getLastName();
        }
        return auth.getName();
    }

    private String toSafeJson(Object value) {
        if (value == null) return null;
        if (value instanceof String s) {
            String trimmed = s.trim();
            if ((trimmed.startsWith("{") && trimmed.endsWith("}")) || (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
                return trimmed;
            }
            try {
                return objectMapper.writeValueAsString(Map.of("value", trimmed));
            } catch (Exception e) {
                return null;
            }
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return null;
        }
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "Audit event recorded";
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }
}
