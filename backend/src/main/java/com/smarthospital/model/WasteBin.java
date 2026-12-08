package com.smarthospital.model;

import com.smarthospital.model.enums.WasteCategory;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "waste_bins")
public class WasteBin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "bin_id")
    private Long binId;

    @Column(name = "bin_code", nullable = false, unique = true, length = 50)
    private String binCode;

    @Column(name = "bin_name", nullable = false, length = 150)
    private String binName;

    @Column(name = "qr_code_identifier", nullable = false, unique = true, length = 100)
    private String qrCodeIdentifier;

    @Enumerated(EnumType.STRING)
    @Column(name = "waste_category", nullable = false, length = 50)
    private WasteCategory wasteCategory;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ward_id")
    private Ward ward;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    private Room room;

    @Column(name = "location_name", length = 200)
    private String locationName;

    @Column(name = "capacity_kg", nullable = false, precision = 6, scale = 2)
    private BigDecimal capacityKg = new BigDecimal("20.00");

    @Column(name = "current_weight_kg", nullable = false, precision = 6, scale = 2)
    private BigDecimal currentWeightKg = BigDecimal.ZERO;

    @Column(name = "fill_percentage", nullable = false)
    private Integer fillPercentage = 0;

    @Column(name = "status", nullable = false, length = 40)
    private String status = "NORMAL";

    @Column(name = "last_emptied_at")
    private LocalDateTime lastEmptiedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public WasteBin() {}

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (capacityKg == null) capacityKg = new BigDecimal("20.00");
        if (currentWeightKg == null) currentWeightKg = BigDecimal.ZERO;
        if (fillPercentage == null) fillPercentage = 0;
        if (status == null) status = "NORMAL";
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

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

    public Ward getWard() { return ward; }
    public void setWard(Ward ward) { this.ward = ward; }

    public Room getRoom() { return room; }
    public void setRoom(Room room) { this.room = room; }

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

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
