package com.smarthospital.model;

import com.smarthospital.model.enums.EquipmentCategory;
import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.EquipmentStatus;
import com.smarthospital.model.enums.OperationalStatus;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "equipment")
public class Equipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "equipment_id")
    private Long equipmentId;

    @Column(name = "equipment_code", nullable = false, unique = true, length = 50)
    private String equipmentCode;

    @Column(name = "serial_number", nullable = false, unique = true, length = 100)
    private String serialNumber;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 50)
    private EquipmentCategory category;

    @Column(name = "location_name", length = 200)
    private String locationName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_ward_id")
    private Ward currentWard;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_room_id")
    private Room currentRoom;

    @Column(name = "qr_code_identifier", nullable = false, unique = true, length = 100)
    private String qrCodeIdentifier;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 50)
    private EquipmentStatus status = EquipmentStatus.AVAILABLE;

    @Enumerated(EnumType.STRING)
    @Column(name = "operational_status", nullable = false, length = 50)
    private OperationalStatus operationalStatus = OperationalStatus.AVAILABLE_STERILE;

    @Column(name = "purchase_date")
    private LocalDate purchaseDate;

    @Column(name = "last_maintenance_date")
    private LocalDate lastMaintenanceDate;

    @Column(name = "next_maintenance_due")
    private LocalDate nextMaintenanceDue;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_status", length = 50)
    private EquipmentCondition condition = EquipmentCondition.GOOD;

    @Column(name = "model_number", length = 100)
    private String modelNumber;

    @Column(name = "manufacturer", length = 150)
    private String manufacturer;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Equipment() {}

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (status == null) status = EquipmentStatus.AVAILABLE;
        if (condition == null) condition = EquipmentCondition.GOOD;
        if (operationalStatus == null) operationalStatus = mapToOperationalStatus(status);
        if (nextMaintenanceDue == null) nextMaintenanceDue = LocalDate.now().plusMonths(6);
        if (locationName == null || locationName.isBlank()) {
            if (currentRoom != null) {
                locationName = "Room " + currentRoom.getRoomNumber() + (currentWard != null ? " (" + currentWard.getName() + ")" : "");
            } else if (currentWard != null) {
                locationName = currentWard.getName();
            } else {
                locationName = "Central Equipment Pool";
            }
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        if (operationalStatus == null) operationalStatus = mapToOperationalStatus(status);
    }

    private OperationalStatus mapToOperationalStatus(EquipmentStatus eqStatus) {
        if (eqStatus == null) return OperationalStatus.AVAILABLE_STERILE;
        return switch (eqStatus) {
            case AVAILABLE -> OperationalStatus.AVAILABLE_STERILE;
            case IN_USE -> OperationalStatus.IN_USE;
            case MAINTENANCE -> OperationalStatus.UNDER_MAINTENANCE;
            case DAMAGED -> OperationalStatus.DIRTY_DECONTAMINATION_REQUIRED;
            case RETIRED -> OperationalStatus.DECOMMISSIONED;
        };
    }

    public boolean isMaintenanceDue() {
        return nextMaintenanceDue != null && !nextMaintenanceDue.isAfter(LocalDate.now());
    }

    public Long getEquipmentId() { return equipmentId; }
    public void setEquipmentId(Long equipmentId) { this.equipmentId = equipmentId; }

    public String getEquipmentCode() { return equipmentCode; }
    public void setEquipmentCode(String equipmentCode) { this.equipmentCode = equipmentCode; }

    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public EquipmentCategory getCategory() { return category; }
    public void setCategory(EquipmentCategory category) { this.category = category; }

    public String getLocationName() { return locationName; }
    public void setLocationName(String locationName) { this.locationName = locationName; }

    public String getLocation() { return locationName; }
    public void setLocation(String location) { this.locationName = location; }

    public Ward getCurrentWard() { return currentWard; }
    public void setCurrentWard(Ward currentWard) { this.currentWard = currentWard; }

    public Room getCurrentRoom() { return currentRoom; }
    public void setCurrentRoom(Room currentRoom) { this.currentRoom = currentRoom; }

    public String getQrCodeIdentifier() { return qrCodeIdentifier; }
    public void setQrCodeIdentifier(String qrCodeIdentifier) { this.qrCodeIdentifier = qrCodeIdentifier; }

    public EquipmentStatus getStatus() { return status; }
    public void setStatus(EquipmentStatus status) {
        this.status = status;
        this.operationalStatus = mapToOperationalStatus(status);
    }

    public OperationalStatus getOperationalStatus() { return operationalStatus; }
    public void setOperationalStatus(OperationalStatus operationalStatus) { this.operationalStatus = operationalStatus; }

    public LocalDate getPurchaseDate() { return purchaseDate; }
    public void setPurchaseDate(LocalDate purchaseDate) { this.purchaseDate = purchaseDate; }

    public LocalDate getLastMaintenanceDate() { return lastMaintenanceDate; }
    public void setLastMaintenanceDate(LocalDate lastMaintenanceDate) { this.lastMaintenanceDate = lastMaintenanceDate; }

    public LocalDate getNextMaintenanceDue() { return nextMaintenanceDue; }
    public void setNextMaintenanceDue(LocalDate nextMaintenanceDue) { this.nextMaintenanceDue = nextMaintenanceDue; }

    public EquipmentCondition getCondition() { return condition; }
    public void setCondition(EquipmentCondition condition) { this.condition = condition; }

    public String getModelNumber() { return modelNumber; }
    public void setModelNumber(String modelNumber) { this.modelNumber = modelNumber; }

    public String getManufacturer() { return manufacturer; }
    public void setManufacturer(String manufacturer) { this.manufacturer = manufacturer; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
