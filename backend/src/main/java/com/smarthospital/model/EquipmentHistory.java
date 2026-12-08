package com.smarthospital.model;

import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.EquipmentStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "equipment_history")
public class EquipmentHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id")
    private Long historyId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "equipment_id", nullable = false)
    private Equipment equipment;

    @Column(name = "action", nullable = false, length = 100)
    private String action;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", length = 50)
    private EquipmentStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", length = 50)
    private EquipmentStatus newStatus;

    @Column(name = "previous_location", length = 150)
    private String previousLocation;

    @Column(name = "new_location", length = 150)
    private String newLocation;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_condition", length = 50)
    private EquipmentCondition previousCondition;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_condition", length = 50)
    private EquipmentCondition newCondition;

    @Column(name = "performed_by", length = 100)
    private String performedBy;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private LocalDateTime recordedAt;

    public EquipmentHistory() {}

    public EquipmentHistory(Equipment equipment, String action, EquipmentStatus previousStatus, EquipmentStatus newStatus,
                            String previousLocation, String newLocation, EquipmentCondition previousCondition,
                            EquipmentCondition newCondition, String performedBy, String notes) {
        this.equipment = equipment;
        this.action = action;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.previousLocation = previousLocation;
        this.newLocation = newLocation;
        this.previousCondition = previousCondition;
        this.newCondition = newCondition;
        this.performedBy = performedBy;
        this.notes = notes;
        this.recordedAt = LocalDateTime.now();
    }

    @PrePersist
    protected void onCreate() {
        if (recordedAt == null) {
            recordedAt = LocalDateTime.now();
        }
    }

    public Long getHistoryId() { return historyId; }
    public void setHistoryId(Long historyId) { this.historyId = historyId; }

    public Equipment getEquipment() { return equipment; }
    public void setEquipment(Equipment equipment) { this.equipment = equipment; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public EquipmentStatus getPreviousStatus() { return previousStatus; }
    public void setPreviousStatus(EquipmentStatus previousStatus) { this.previousStatus = previousStatus; }

    public EquipmentStatus getNewStatus() { return newStatus; }
    public void setNewStatus(EquipmentStatus newStatus) { this.newStatus = newStatus; }

    public String getPreviousLocation() { return previousLocation; }
    public void setPreviousLocation(String previousLocation) { this.previousLocation = previousLocation; }

    public String getNewLocation() { return newLocation; }
    public void setNewLocation(String newLocation) { this.newLocation = newLocation; }

    public EquipmentCondition getPreviousCondition() { return previousCondition; }
    public void setPreviousCondition(EquipmentCondition previousCondition) { this.previousCondition = previousCondition; }

    public EquipmentCondition getNewCondition() { return newCondition; }
    public void setNewCondition(EquipmentCondition newCondition) { this.newCondition = newCondition; }

    public String getPerformedBy() { return performedBy; }
    public void setPerformedBy(String performedBy) { this.performedBy = performedBy; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }
}
