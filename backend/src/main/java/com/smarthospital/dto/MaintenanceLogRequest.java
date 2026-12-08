package com.smarthospital.dto;

import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.EquipmentStatus;
import com.smarthospital.model.enums.MaintenanceType;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public class MaintenanceLogRequest {

    @NotNull(message = "Maintenance type is required")
    private MaintenanceType maintenanceType;

    private String partsReplaced;

    private BigDecimal cost = BigDecimal.ZERO;

    private String status = "SUCCESSFUL_PASSED";

    @NotNull(message = "Next scheduled maintenance date is required")
    private LocalDate nextScheduledDate;

    private String remarks;

    private String performedByStaffName;

    private EquipmentCondition updateConditionTo;

    private EquipmentCondition conditionAfter;

    private EquipmentStatus updateEquipmentStatusTo;

    public MaintenanceLogRequest() {}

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

    public String getPerformedByStaffName() { return performedByStaffName; }
    public void setPerformedByStaffName(String performedByStaffName) { this.performedByStaffName = performedByStaffName; }

    public EquipmentCondition getUpdateConditionTo() { return updateConditionTo; }
    public void setUpdateConditionTo(EquipmentCondition updateConditionTo) { this.updateConditionTo = updateConditionTo; }

    public EquipmentCondition getConditionAfter() { return conditionAfter; }
    public void setConditionAfter(EquipmentCondition conditionAfter) { this.conditionAfter = conditionAfter; }

    public EquipmentStatus getUpdateEquipmentStatusTo() { return updateEquipmentStatusTo; }
    public void setUpdateEquipmentStatusTo(EquipmentStatus updateEquipmentStatusTo) { this.updateEquipmentStatusTo = updateEquipmentStatusTo; }
}
