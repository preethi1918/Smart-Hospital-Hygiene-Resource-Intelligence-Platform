package com.smarthospital.dto;

import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.MaintenancePriority;
import com.smarthospital.model.enums.MaintenanceRequestStatus;
import com.smarthospital.model.enums.MaintenanceType;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class MaintenanceDtos {

    public static class CreateRequest {
        private Long equipmentId;
        private Integer wardId;
        private Long roomId;
        @NotBlank(message = "Maintenance title is required")
        private String title;
        @NotBlank(message = "Problem description is required")
        private String problemDescription;
        private MaintenanceType maintenanceType = MaintenanceType.CORRECTIVE_BREAKDOWN;
        private MaintenancePriority priority = MaintenancePriority.MEDIUM;
        private Long assignedToUserId;
        private String assignedTechnicianName;
        private LocalDate scheduledDate;
        private Integer preventiveIntervalDays;
        private Boolean faultReport = Boolean.FALSE;

        public Long getEquipmentId() { return equipmentId; }
        public void setEquipmentId(Long equipmentId) { this.equipmentId = equipmentId; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public Long getRoomId() { return roomId; }
        public void setRoomId(Long roomId) { this.roomId = roomId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getProblemDescription() { return problemDescription; }
        public void setProblemDescription(String problemDescription) { this.problemDescription = problemDescription; }
        public MaintenanceType getMaintenanceType() { return maintenanceType; }
        public void setMaintenanceType(MaintenanceType maintenanceType) { this.maintenanceType = maintenanceType; }
        public MaintenancePriority getPriority() { return priority; }
        public void setPriority(MaintenancePriority priority) { this.priority = priority; }
        public Long getAssignedToUserId() { return assignedToUserId; }
        public void setAssignedToUserId(Long assignedToUserId) { this.assignedToUserId = assignedToUserId; }
        public String getAssignedTechnicianName() { return assignedTechnicianName; }
        public void setAssignedTechnicianName(String assignedTechnicianName) { this.assignedTechnicianName = assignedTechnicianName; }
        public LocalDate getScheduledDate() { return scheduledDate; }
        public void setScheduledDate(LocalDate scheduledDate) { this.scheduledDate = scheduledDate; }
        public Integer getPreventiveIntervalDays() { return preventiveIntervalDays; }
        public void setPreventiveIntervalDays(Integer preventiveIntervalDays) { this.preventiveIntervalDays = preventiveIntervalDays; }
        public Boolean getFaultReport() { return faultReport; }
        public void setFaultReport(Boolean faultReport) { this.faultReport = faultReport; }
    }

    public static class AssignRequest {
        private Long assignedToUserId;
        private String assignedTechnicianName;
        private LocalDate scheduledDate;

        public Long getAssignedToUserId() { return assignedToUserId; }
        public void setAssignedToUserId(Long assignedToUserId) { this.assignedToUserId = assignedToUserId; }
        public String getAssignedTechnicianName() { return assignedTechnicianName; }
        public void setAssignedTechnicianName(String assignedTechnicianName) { this.assignedTechnicianName = assignedTechnicianName; }
        public LocalDate getScheduledDate() { return scheduledDate; }
        public void setScheduledDate(LocalDate scheduledDate) { this.scheduledDate = scheduledDate; }
    }

    public static class CompleteRequest {
        private String partsReplaced;
        private BigDecimal cost;
        private LocalDate nextScheduledDate;
        private EquipmentCondition conditionAfter = EquipmentCondition.GOOD;
        private String resolutionNotes;
        private Long downtimeMinutes;

        public String getPartsReplaced() { return partsReplaced; }
        public void setPartsReplaced(String partsReplaced) { this.partsReplaced = partsReplaced; }
        public BigDecimal getCost() { return cost; }
        public void setCost(BigDecimal cost) { this.cost = cost; }
        public LocalDate getNextScheduledDate() { return nextScheduledDate; }
        public void setNextScheduledDate(LocalDate nextScheduledDate) { this.nextScheduledDate = nextScheduledDate; }
        public EquipmentCondition getConditionAfter() { return conditionAfter; }
        public void setConditionAfter(EquipmentCondition conditionAfter) { this.conditionAfter = conditionAfter; }
        public String getResolutionNotes() { return resolutionNotes; }
        public void setResolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; }
        public Long getDowntimeMinutes() { return downtimeMinutes; }
        public void setDowntimeMinutes(Long downtimeMinutes) { this.downtimeMinutes = downtimeMinutes; }
    }

    public static class Response {
        private Long requestId;
        private String requestCode;
        private Long equipmentId;
        private String equipmentCode;
        private String equipmentName;
        private Integer wardId;
        private String wardName;
        private Long roomId;
        private String roomNumber;
        private String title;
        private String problemDescription;
        private MaintenanceType maintenanceType;
        private MaintenancePriority priority;
        private MaintenanceRequestStatus status;
        private Long requestedByUserId;
        private String requestedByName;
        private Long assignedToUserId;
        private String assignedTechnicianName;
        private LocalDate scheduledDate;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
        private Long downtimeMinutes;
        private Integer preventiveIntervalDays;
        private String resolutionNotes;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Long getRequestId() { return requestId; }
        public void setRequestId(Long requestId) { this.requestId = requestId; }
        public String getRequestCode() { return requestCode; }
        public void setRequestCode(String requestCode) { this.requestCode = requestCode; }
        public Long getEquipmentId() { return equipmentId; }
        public void setEquipmentId(Long equipmentId) { this.equipmentId = equipmentId; }
        public String getEquipmentCode() { return equipmentCode; }
        public void setEquipmentCode(String equipmentCode) { this.equipmentCode = equipmentCode; }
        public String getEquipmentName() { return equipmentName; }
        public void setEquipmentName(String equipmentName) { this.equipmentName = equipmentName; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public String getWardName() { return wardName; }
        public void setWardName(String wardName) { this.wardName = wardName; }
        public Long getRoomId() { return roomId; }
        public void setRoomId(Long roomId) { this.roomId = roomId; }
        public String getRoomNumber() { return roomNumber; }
        public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getProblemDescription() { return problemDescription; }
        public void setProblemDescription(String problemDescription) { this.problemDescription = problemDescription; }
        public MaintenanceType getMaintenanceType() { return maintenanceType; }
        public void setMaintenanceType(MaintenanceType maintenanceType) { this.maintenanceType = maintenanceType; }
        public MaintenancePriority getPriority() { return priority; }
        public void setPriority(MaintenancePriority priority) { this.priority = priority; }
        public MaintenanceRequestStatus getStatus() { return status; }
        public void setStatus(MaintenanceRequestStatus status) { this.status = status; }
        public Long getRequestedByUserId() { return requestedByUserId; }
        public void setRequestedByUserId(Long requestedByUserId) { this.requestedByUserId = requestedByUserId; }
        public String getRequestedByName() { return requestedByName; }
        public void setRequestedByName(String requestedByName) { this.requestedByName = requestedByName; }
        public Long getAssignedToUserId() { return assignedToUserId; }
        public void setAssignedToUserId(Long assignedToUserId) { this.assignedToUserId = assignedToUserId; }
        public String getAssignedTechnicianName() { return assignedTechnicianName; }
        public void setAssignedTechnicianName(String assignedTechnicianName) { this.assignedTechnicianName = assignedTechnicianName; }
        public LocalDate getScheduledDate() { return scheduledDate; }
        public void setScheduledDate(LocalDate scheduledDate) { this.scheduledDate = scheduledDate; }
        public LocalDateTime getStartedAt() { return startedAt; }
        public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
        public LocalDateTime getCompletedAt() { return completedAt; }
        public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
        public Long getDowntimeMinutes() { return downtimeMinutes; }
        public void setDowntimeMinutes(Long downtimeMinutes) { this.downtimeMinutes = downtimeMinutes; }
        public Integer getPreventiveIntervalDays() { return preventiveIntervalDays; }
        public void setPreventiveIntervalDays(Integer preventiveIntervalDays) { this.preventiveIntervalDays = preventiveIntervalDays; }
        public String getResolutionNotes() { return resolutionNotes; }
        public void setResolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; }
        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    }
}
