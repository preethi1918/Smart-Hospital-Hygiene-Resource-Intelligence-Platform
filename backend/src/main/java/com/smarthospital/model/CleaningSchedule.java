package com.smarthospital.model;

import com.smarthospital.model.enums.CleaningLocationType;
import com.smarthospital.model.enums.CleaningMethod;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "cleaning_schedules")
public class CleaningSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "schedule_id")
    private Long scheduleId;

    @Column(name = "schedule_code", nullable = false, unique = true, length = 60)
    private String scheduleCode;

    @Column(name = "schedule_name", nullable = false, length = 150)
    private String scheduleName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ward_id")
    private Ward ward;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_type", nullable = false, length = 30)
    private CleaningLocationType locationType = CleaningLocationType.ROOM;

    @Enumerated(EnumType.STRING)
    @Column(name = "cleaning_method", nullable = false, length = 50)
    private CleaningMethod cleaningMethod = CleaningMethod.SURFACE_CHEMICAL_WIPE;

    @Column(name = "frequency_hours", nullable = false)
    private Integer frequencyHours = 12;

    @Column(name = "is_deep_cleaning", nullable = false)
    private Boolean isDeepCleaning = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_staff_id")
    private User assignedStaff;

    @Column(name = "checklist_template_json", columnDefinition = "TEXT")
    private String checklistTemplateJson;

    @Column(name = "next_due_at", nullable = false)
    private LocalDateTime nextDueAt;

    @Column(name = "last_executed_at")
    private LocalDateTime lastExecutedAt;

    @Column(name = "active", nullable = false)
    private Boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.nextDueAt == null) {
            this.nextDueAt = now.plusHours(this.frequencyHours != null ? this.frequencyHours : 12);
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getScheduleId() { return scheduleId; }
    public void setScheduleId(Long scheduleId) { this.scheduleId = scheduleId; }

    public String getScheduleCode() { return scheduleCode; }
    public void setScheduleCode(String scheduleCode) { this.scheduleCode = scheduleCode; }

    public String getScheduleName() { return scheduleName; }
    public void setScheduleName(String scheduleName) { this.scheduleName = scheduleName; }

    public Room getRoom() { return room; }
    public void setRoom(Room room) { this.room = room; }

    public Ward getWard() { return ward; }
    public void setWard(Ward ward) { this.ward = ward; }

    public CleaningLocationType getLocationType() { return locationType; }
    public void setLocationType(CleaningLocationType locationType) { this.locationType = locationType; }

    public CleaningMethod getCleaningMethod() { return cleaningMethod; }
    public void setCleaningMethod(CleaningMethod cleaningMethod) { this.cleaningMethod = cleaningMethod; }

    public Integer getFrequencyHours() { return frequencyHours; }
    public void setFrequencyHours(Integer frequencyHours) { this.frequencyHours = frequencyHours; }

    public Boolean getIsDeepCleaning() { return isDeepCleaning; }
    public void setIsDeepCleaning(Boolean deepCleaning) { isDeepCleaning = deepCleaning; }

    public User getAssignedStaff() { return assignedStaff; }
    public void setAssignedStaff(User assignedStaff) { this.assignedStaff = assignedStaff; }

    public String getChecklistTemplateJson() { return checklistTemplateJson; }
    public void setChecklistTemplateJson(String checklistTemplateJson) { this.checklistTemplateJson = checklistTemplateJson; }

    public LocalDateTime getNextDueAt() { return nextDueAt; }
    public void setNextDueAt(LocalDateTime nextDueAt) { this.nextDueAt = nextDueAt; }

    public LocalDateTime getLastExecutedAt() { return lastExecutedAt; }
    public void setLastExecutedAt(LocalDateTime lastExecutedAt) { this.lastExecutedAt = lastExecutedAt; }

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
