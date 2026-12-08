package com.smarthospital.dto;

import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.EquipmentStatus;
import java.time.LocalDateTime;

public class EquipmentHistoryResponse {

    private Long historyId;
    private Long equipmentId;
    private String equipmentCode;
    private String equipmentName;
    private String action;
    private EquipmentStatus previousStatus;
    private EquipmentStatus newStatus;
    private String previousLocation;
    private String newLocation;
    private EquipmentCondition previousCondition;
    private EquipmentCondition newCondition;
    private String performedBy;
    private String notes;
    private LocalDateTime recordedAt;

    public EquipmentHistoryResponse() {}

    public Long getHistoryId() { return historyId; }
    public void setHistoryId(Long historyId) { this.historyId = historyId; }

    public Long getEquipmentId() { return equipmentId; }
    public void setEquipmentId(Long equipmentId) { this.equipmentId = equipmentId; }

    public String getEquipmentCode() { return equipmentCode; }
    public void setEquipmentCode(String equipmentCode) { this.equipmentCode = equipmentCode; }

    public String getEquipmentName() { return equipmentName; }
    public void setEquipmentName(String equipmentName) { this.equipmentName = equipmentName; }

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
