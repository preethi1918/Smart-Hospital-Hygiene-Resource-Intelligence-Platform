package com.smarthospital.dto;

import com.smarthospital.model.enums.HazardStatus;
import com.smarthospital.model.enums.WasteCategory;
import com.smarthospital.model.enums.WasteWorkflowStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class WasteDtos {

    public static class CategoryConfigRequest {
        @NotBlank(message = "Category code is required")
        private String categoryCode;
        @NotBlank(message = "Display name is required")
        private String displayName;
        @NotBlank(message = "Bag color is required")
        private String bagColor;
        private String colorHex = "#f59e0b";
        private String complianceStandard = "BMW Management Rules 2016";
        private Integer maxRetentionHours = 24;
        @NotBlank(message = "Disposal method is required")
        private String disposalMethod;
        private String segregationInstructions;
        private Boolean active = Boolean.TRUE;

        public String getCategoryCode() { return categoryCode; }
        public void setCategoryCode(String categoryCode) { this.categoryCode = categoryCode; }
        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }
        public String getBagColor() { return bagColor; }
        public void setBagColor(String bagColor) { this.bagColor = bagColor; }
        public String getColorHex() { return colorHex; }
        public void setColorHex(String colorHex) { this.colorHex = colorHex; }
        public String getComplianceStandard() { return complianceStandard; }
        public void setComplianceStandard(String complianceStandard) { this.complianceStandard = complianceStandard; }
        public Integer getMaxRetentionHours() { return maxRetentionHours; }
        public void setMaxRetentionHours(Integer maxRetentionHours) { this.maxRetentionHours = maxRetentionHours; }
        public String getDisposalMethod() { return disposalMethod; }
        public void setDisposalMethod(String disposalMethod) { this.disposalMethod = disposalMethod; }
        public String getSegregationInstructions() { return segregationInstructions; }
        public void setSegregationInstructions(String segregationInstructions) { this.segregationInstructions = segregationInstructions; }
        public Boolean getActive() { return active; }
        public void setActive(Boolean active) { this.active = active; }
    }

    public static class BinRequest {
        @NotBlank(message = "Bin code is required")
        private String binCode;
        @NotBlank(message = "Bin name is required")
        private String binName;
        private String qrCodeIdentifier;
        @NotNull(message = "Waste category is required")
        private WasteCategory wasteCategory;
        private Integer wardId;
        private Long roomId;
        private String locationName;
        private BigDecimal capacityKg = new BigDecimal("25.00");
        private BigDecimal currentWeightKg = BigDecimal.ZERO;

        public String getBinCode() { return binCode; }
        public void setBinCode(String binCode) { this.binCode = binCode; }
        public String getBinName() { return binName; }
        public void setBinName(String binName) { this.binName = binName; }
        public String getQrCodeIdentifier() { return qrCodeIdentifier; }
        public void setQrCodeIdentifier(String qrCodeIdentifier) { this.qrCodeIdentifier = qrCodeIdentifier; }
        public WasteCategory getWasteCategory() { return wasteCategory; }
        public void setWasteCategory(WasteCategory wasteCategory) { this.wasteCategory = wasteCategory; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public Long getRoomId() { return roomId; }
        public void setRoomId(Long roomId) { this.roomId = roomId; }
        public String getLocationName() { return locationName; }
        public void setLocationName(String locationName) { this.locationName = locationName; }
        public BigDecimal getCapacityKg() { return capacityKg; }
        public void setCapacityKg(BigDecimal capacityKg) { this.capacityKg = capacityKg; }
        public BigDecimal getCurrentWeightKg() { return currentWeightKg; }
        public void setCurrentWeightKg(BigDecimal currentWeightKg) { this.currentWeightKg = currentWeightKg; }
    }

    public static class WasteLogRequest {
        @NotNull(message = "Ward ID is required")
        private Integer wardId;
        private Long roomId;
        private Long wasteBinId;
        @NotNull(message = "Waste category is required")
        private WasteCategory wasteCategory;
        private String containerBarcodeOrRfid;
        @NotNull(message = "Weight is required")
        @DecimalMin(value = "0.1", message = "Weight must be positive")
        private BigDecimal weightKg;
        private Integer fillPercentage = 60;
        private String disposalDestination;
        private HazardStatus hazardStatus = HazardStatus.CONTAINED_SEALED;
        private WasteWorkflowStatus workflowStatus = WasteWorkflowStatus.GENERATED;
        private Boolean segregationVerified = Boolean.TRUE;
        private String responsibleStaffName;
        private String notes;

        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public Long getRoomId() { return roomId; }
        public void setRoomId(Long roomId) { this.roomId = roomId; }
        public Long getWasteBinId() { return wasteBinId; }
        public void setWasteBinId(Long wasteBinId) { this.wasteBinId = wasteBinId; }
        public WasteCategory getWasteCategory() { return wasteCategory; }
        public void setWasteCategory(WasteCategory wasteCategory) { this.wasteCategory = wasteCategory; }
        public String getContainerBarcodeOrRfid() { return containerBarcodeOrRfid; }
        public void setContainerBarcodeOrRfid(String containerBarcodeOrRfid) { this.containerBarcodeOrRfid = containerBarcodeOrRfid; }
        public BigDecimal getWeightKg() { return weightKg; }
        public void setWeightKg(BigDecimal weightKg) { this.weightKg = weightKg; }
        public Integer getFillPercentage() { return fillPercentage; }
        public void setFillPercentage(Integer fillPercentage) { this.fillPercentage = fillPercentage; }
        public String getDisposalDestination() { return disposalDestination; }
        public void setDisposalDestination(String disposalDestination) { this.disposalDestination = disposalDestination; }
        public HazardStatus getHazardStatus() { return hazardStatus; }
        public void setHazardStatus(HazardStatus hazardStatus) { this.hazardStatus = hazardStatus; }
        public WasteWorkflowStatus getWorkflowStatus() { return workflowStatus; }
        public void setWorkflowStatus(WasteWorkflowStatus workflowStatus) { this.workflowStatus = workflowStatus; }
        public Boolean getSegregationVerified() { return segregationVerified; }
        public void setSegregationVerified(Boolean segregationVerified) { this.segregationVerified = segregationVerified; }
        public String getResponsibleStaffName() { return responsibleStaffName; }
        public void setResponsibleStaffName(String responsibleStaffName) { this.responsibleStaffName = responsibleStaffName; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    public static class DisposeRequest {
        private String disposalDestination;
        private HazardStatus hazardStatus = HazardStatus.TRANSFER_COMPLETED;
        private String notes;

        public String getDisposalDestination() { return disposalDestination; }
        public void setDisposalDestination(String disposalDestination) { this.disposalDestination = disposalDestination; }
        public HazardStatus getHazardStatus() { return hazardStatus; }
        public void setHazardStatus(HazardStatus hazardStatus) { this.hazardStatus = hazardStatus; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    public static class BinResponse {
        private Long binId;
        private String binCode;
        private String binName;
        private String qrCodeIdentifier;
        private WasteCategory wasteCategory;
        private Integer wardId;
        private String wardName;
        private Long roomId;
        private String roomNumber;
        private String locationName;
        private BigDecimal capacityKg;
        private BigDecimal currentWeightKg;
        private Integer fillPercentage;
        private String status;
        private LocalDateTime lastEmptiedAt;

        public Long getBinId() { return binId; }
        public void setBinId(Long binId) { this.binId = binId; }
        public String getBinCode() { return binCode; }
        public void setBinCode(String binCode) { this.binCode = binCode; }
        public String getBinName() { return binName; }
        public void setBinName(String binName) { this.binName = binName; }
        public String getQrCodeIdentifier() { return qrCodeIdentifier; }
        public void setQrCodeIdentifier(String qrCodeIdentifier) { this.qrCodeIdentifier = qrCodeIdentifier; }
        public WasteCategory getWasteCategory() { return wasteCategory; }
        public void setWasteCategory(WasteCategory wasteCategory) { this.wasteCategory = wasteCategory; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public String getWardName() { return wardName; }
        public void setWardName(String wardName) { this.wardName = wardName; }
        public Long getRoomId() { return roomId; }
        public void setRoomId(Long roomId) { this.roomId = roomId; }
        public String getRoomNumber() { return roomNumber; }
        public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber; }
        public String getLocationName() { return locationName; }
        public void setLocationName(String locationName) { this.locationName = locationName; }
        public BigDecimal getCapacityKg() { return capacityKg; }
        public void setCapacityKg(BigDecimal capacityKg) { this.capacityKg = capacityKg; }
        public BigDecimal getCurrentWeightKg() { return currentWeightKg; }
        public void setCurrentWeightKg(BigDecimal currentWeightKg) { this.currentWeightKg = currentWeightKg; }
        public Integer getFillPercentage() { return fillPercentage; }
        public void setFillPercentage(Integer fillPercentage) { this.fillPercentage = fillPercentage; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public LocalDateTime getLastEmptiedAt() { return lastEmptiedAt; }
        public void setLastEmptiedAt(LocalDateTime lastEmptiedAt) { this.lastEmptiedAt = lastEmptiedAt; }
    }

    public static class WasteLogResponse {
        private Long wasteLogId;
        private String manifestNumber;
        private Integer wardId;
        private String wardName;
        private Long roomId;
        private String roomNumber;
        private Long wasteBinId;
        private String wasteBinCode;
        private WasteCategory wasteCategory;
        private String containerBarcodeOrRfid;
        private BigDecimal weightKg;
        private Integer fillPercentage;
        private String disposalDestination;
        private HazardStatus hazardStatus;
        private WasteWorkflowStatus workflowStatus;
        private Boolean segregationVerified;
        private String responsibleStaffName;
        private LocalDateTime collectedAt;
        private LocalDateTime disposedAt;
        private String notes;

        public Long getWasteLogId() { return wasteLogId; }
        public void setWasteLogId(Long wasteLogId) { this.wasteLogId = wasteLogId; }
        public String getManifestNumber() { return manifestNumber; }
        public void setManifestNumber(String manifestNumber) { this.manifestNumber = manifestNumber; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public String getWardName() { return wardName; }
        public void setWardName(String wardName) { this.wardName = wardName; }
        public Long getRoomId() { return roomId; }
        public void setRoomId(Long roomId) { this.roomId = roomId; }
        public String getRoomNumber() { return roomNumber; }
        public void setRoomNumber(String roomNumber) { this.roomNumber = roomNumber; }
        public Long getWasteBinId() { return wasteBinId; }
        public void setWasteBinId(Long wasteBinId) { this.wasteBinId = wasteBinId; }
        public String getWasteBinCode() { return wasteBinCode; }
        public void setWasteBinCode(String wasteBinCode) { this.wasteBinCode = wasteBinCode; }
        public WasteCategory getWasteCategory() { return wasteCategory; }
        public void setWasteCategory(WasteCategory wasteCategory) { this.wasteCategory = wasteCategory; }
        public String getContainerBarcodeOrRfid() { return containerBarcodeOrRfid; }
        public void setContainerBarcodeOrRfid(String containerBarcodeOrRfid) { this.containerBarcodeOrRfid = containerBarcodeOrRfid; }
        public BigDecimal getWeightKg() { return weightKg; }
        public void setWeightKg(BigDecimal weightKg) { this.weightKg = weightKg; }
        public Integer getFillPercentage() { return fillPercentage; }
        public void setFillPercentage(Integer fillPercentage) { this.fillPercentage = fillPercentage; }
        public String getDisposalDestination() { return disposalDestination; }
        public void setDisposalDestination(String disposalDestination) { this.disposalDestination = disposalDestination; }
        public HazardStatus getHazardStatus() { return hazardStatus; }
        public void setHazardStatus(HazardStatus hazardStatus) { this.hazardStatus = hazardStatus; }
        public WasteWorkflowStatus getWorkflowStatus() { return workflowStatus; }
        public void setWorkflowStatus(WasteWorkflowStatus workflowStatus) { this.workflowStatus = workflowStatus; }
        public Boolean getSegregationVerified() { return segregationVerified; }
        public void setSegregationVerified(Boolean segregationVerified) { this.segregationVerified = segregationVerified; }
        public String getResponsibleStaffName() { return responsibleStaffName; }
        public void setResponsibleStaffName(String responsibleStaffName) { this.responsibleStaffName = responsibleStaffName; }
        public LocalDateTime getCollectedAt() { return collectedAt; }
        public void setCollectedAt(LocalDateTime collectedAt) { this.collectedAt = collectedAt; }
        public LocalDateTime getDisposedAt() { return disposedAt; }
        public void setDisposedAt(LocalDateTime disposedAt) { this.disposedAt = disposedAt; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }
}
