package com.smarthospital.dto;

import java.util.HashMap;
import java.util.Map;

public class EquipmentStatsResponse {

    private long totalEquipment;
    private long availableCount;
    private long inUseCount;
    private long maintenanceCount;
    private long damagedCount;
    private long retiredCount;
    private long maintenanceDueCount;
    private long overdueMaintenanceCount;
    private long totalMaintenanceRecords;
    private Map<String, Long> categoryCounts = new HashMap<>();
    private Map<String, Long> conditionCounts = new HashMap<>();

    public EquipmentStatsResponse() {}

    public long getTotalEquipment() { return totalEquipment; }
    public void setTotalEquipment(long totalEquipment) { this.totalEquipment = totalEquipment; }

    public long getAvailableCount() { return availableCount; }
    public void setAvailableCount(long availableCount) { this.availableCount = availableCount; }

    public long getInUseCount() { return inUseCount; }
    public void setInUseCount(long inUseCount) { this.inUseCount = inUseCount; }

    public long getMaintenanceCount() { return maintenanceCount; }
    public void setMaintenanceCount(long maintenanceCount) { this.maintenanceCount = maintenanceCount; }

    public long getDamagedCount() { return damagedCount; }
    public void setDamagedCount(long damagedCount) { this.damagedCount = damagedCount; }

    public long getRetiredCount() { return retiredCount; }
    public void setRetiredCount(long retiredCount) { this.retiredCount = retiredCount; }

    public long getMaintenanceDueCount() { return maintenanceDueCount; }
    public void setMaintenanceDueCount(long maintenanceDueCount) { this.maintenanceDueCount = maintenanceDueCount; }

    public long getOverdueMaintenanceCount() { return overdueMaintenanceCount; }
    public void setOverdueMaintenanceCount(long overdueMaintenanceCount) { this.overdueMaintenanceCount = overdueMaintenanceCount; }

    public long getTotalMaintenanceRecords() { return totalMaintenanceRecords; }
    public void setTotalMaintenanceRecords(long totalMaintenanceRecords) { this.totalMaintenanceRecords = totalMaintenanceRecords; }

    public Map<String, Long> getCategoryCounts() { return categoryCounts; }
    public void setCategoryCounts(Map<String, Long> categoryCounts) { this.categoryCounts = categoryCounts; }

    public Map<String, Long> getConditionCounts() { return conditionCounts; }
    public void setConditionCounts(Map<String, Long> conditionCounts) { this.conditionCounts = conditionCounts; }
}
