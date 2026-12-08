package com.smarthospital.service;

import com.smarthospital.model.HospitalSetting;
import com.smarthospital.model.User;
import com.smarthospital.repository.HospitalSettingRepository;
import com.smarthospital.repository.UserRepository;
import com.smarthospital.security.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class SettingsService {

    private final HospitalSettingRepository settingRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public SettingsService(HospitalSettingRepository settingRepository,
                           UserRepository userRepository,
                           AuditService auditService) {
        this.settingRepository = settingRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllSettings() {
        return settingRepository.findAllByOrderByCategoryAscSettingKeyAsc().stream()
                .map(s -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("settingId", s.getSettingId());
                    m.put("settingKey", s.getSettingKey());
                    m.put("settingValue", s.getSettingValue());
                    m.put("category", s.getCategory());
                    m.put("description", s.getDescription());
                    m.put("updatedAt", s.getUpdatedAt());
                    return m;
                }).collect(Collectors.toList());
    }

    @Transactional
    public List<Map<String, Object>> updateSettings(Map<String, String> updates) {
        User current = resolveCurrentUser();
        for (Map.Entry<String, String> entry : updates.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) continue;
            String key = entry.getKey().trim();
            String val = entry.getValue() != null ? entry.getValue().trim() : "";
            HospitalSetting s = settingRepository.findBySettingKey(key).orElseGet(() -> {
                HospitalSetting ns = new HospitalSetting();
                ns.setSettingKey(key);
                ns.setCategory("GENERAL");
                return ns;
            });
            s.setSettingValue(val);
            s.setUpdatedBy(current);
            settingRepository.save(s);
        }
        auditService.logStateChange("SETTINGS_UPDATED", "HOSPITAL_SETTING", "SYSTEM_CONFIG",
                null, updates, "Updated " + updates.size() + " system threshold/configuration setting(s)");
        return getAllSettings();
    }

    @Transactional(readOnly = true)
    public double getDouble(String key, double defaultValue) {
        return settingRepository.findBySettingKey(key)
                .map(s -> {
                    try { return Double.parseDouble(s.getSettingValue()); } catch (Exception e) { return defaultValue; }
                }).orElse(defaultValue);
    }

    @Transactional(readOnly = true)
    public int getInt(String key, int defaultValue) {
        return settingRepository.findBySettingKey(key)
                .map(s -> {
                    try { return Integer.parseInt(s.getSettingValue()); } catch (Exception e) { return defaultValue; }
                }).orElse(defaultValue);
    }

    @Transactional(readOnly = true)
    public boolean getBoolean(String key, boolean defaultValue) {
        return settingRepository.findBySettingKey(key)
                .map(s -> Boolean.parseBoolean(s.getSettingValue()))
                .orElse(defaultValue);
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }
}
