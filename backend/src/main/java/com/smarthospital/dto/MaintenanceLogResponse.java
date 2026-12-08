package com.smarthospital.dto;

import com.smarthospital.model.enums.MaintenanceType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class MaintenanceLogResponse {

    private Long maintenanceLogId;
    private Long equipmentId;
    private String equipmentCode;
    private String equipmentName;
    private MaintenanceType maintenanceType;
    private String partsReplaced;
    private BigDecimal cost;
    private String status;
    private LocalDate nextScheduledDate;
    private String remarks;
    private String performedByStaff;
    private String performedByStaffName;
    private LocalDateTime performedAt;
    private LocalDateTime createdAt;

    public MaintenanceLogResponse() {}

    public Long getMaintenanceLogId() { return maintenanceLogId; }
    public void setMaintenanceLogId(Long maintenanceLogId) { this.maintenanceLogId = maintenanceLogId; }

    public Long getEquipmentId() { return equipmentId; }
    public void setEquipmentId(Long equipmentId) { this.equipmentId = equipmentId; }

    public String getEquipmentCode() { return equipmentCode; }
    public void setEquipmentCode(String equipmentCode) { this.equipmentCode = equipmentCode; }

    public String getEquipmentName() { return equipmentName; }
    public void setEquipmentName(String equipmentName) { this.equipmentName = equipmentName; }

    public MaintenanceType getMaintenanceType() { return maintenanceType; }
    public void setMaintenanceType(MaintenanceType maintenanceType) { this.maintenanceType = maintenanceType; }

    public String getPartsReplaced() { return partsReplaced; }
    public void setPartsReplaced(String partsReplaced) { this.partsReplaced = partsReplaced; }

    public BigDecimal getCost() { return cost; }
    public void setCost(BigDecimal cost) { this.cost = cost; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDate getNextScheduledDate() { return nextScheduledDate; }
    public void setNextScheduledDate(LocalDate nextScheduledDate) { this.nextScheduledDate = nextScheduledDate; }

    public String getRemarks() { return remarks; }
    public void setRemarks(String remarks) { this.remarks = remarks; }

    public String getPerformedByStaff() { return performedByStaff; }
    public void setPerformedByStaff(String performedByStaff) { this.performedByStaff = performedByStaff; }

    public String getPerformedByStaffName() { return performedByStaffName; }
    public void setPerformedByStaffName(String performedByStaffName) { this.performedByStaffName = performedByStaffName; }

    public LocalDateTime getPerformedAt() { return performedAt; }
    public void setPerformedAt(LocalDateTime performedAt) { this.performedAt = performedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
