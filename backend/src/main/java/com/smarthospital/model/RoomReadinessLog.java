package com.smarthospital.model;

import com.smarthospital.model.enums.ReadinessStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "room_readiness_logs")
public class RoomReadinessLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "readiness_log_id")
    private Long readinessLogId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ward_id")
    private Ward ward;

    @Enumerated(EnumType.STRING)
    @Column(name = "readiness_status", nullable = false, length = 30)
    private ReadinessStatus readinessStatus;

    @Column(name = "readiness_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal readinessScore;

    @Column(name = "cleaning_complete", nullable = false)
    private Boolean cleaningComplete = false;

    @Column(name = "hygiene_passed", nullable = false)
    private Boolean hygienePassed = false;

    @Column(name = "linen_ready", nullable = false)
    private Boolean linenReady = false;

    @Column(name = "equipment_ready", nullable = false)
    private Boolean equipmentReady = false;

    @Column(name = "waste_cleared", nullable = false)
    private Boolean wasteCleared = false;

    @Column(name = "missing_requirements", columnDefinition = "TEXT")
    private String missingRequirements;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "evaluated_by_user_id")
    private User evaluatedBy;

    @Column(name = "evaluated_by_name", length = 120)
    private String evaluatedByName;

    @Column(name = "evaluated_at", nullable = false)
    private LocalDateTime evaluatedAt;

    @PrePersist
    protected void onCreate() {
        if (this.evaluatedAt == null) {
            this.evaluatedAt = LocalDateTime.now();
        }
    }

    public Long getReadinessLogId() { return readinessLogId; }
    public void setReadinessLogId(Long readinessLogId) { this.readinessLogId = readinessLogId; }

    public Room getRoom() { return room; }
    public void setRoom(Room room) { this.room = room; }

    public Ward getWard() { return ward; }
    public void setWard(Ward ward) { this.ward = ward; }

    public ReadinessStatus getReadinessStatus() { return readinessStatus; }
    public void setReadinessStatus(ReadinessStatus readinessStatus) { this.readinessStatus = readinessStatus; }

    public BigDecimal getReadinessScore() { return readinessScore; }
    public void setReadinessScore(BigDecimal readinessScore) { this.readinessScore = readinessScore; }

    public Boolean getCleaningComplete() { return cleaningComplete; }
    public void setCleaningComplete(Boolean cleaningComplete) { this.cleaningComplete = cleaningComplete; }

    public Boolean getHygienePassed() { return hygienePassed; }
    public void setHygienePassed(Boolean hygienePassed) { this.hygienePassed = hygienePassed; }

    public Boolean getLinenReady() { return linenReady; }
    public void setLinenReady(Boolean linenReady) { this.linenReady = linenReady; }

    public Boolean getEquipmentReady() { return equipmentReady; }
    public void setEquipmentReady(Boolean equipmentReady) { this.equipmentReady = equipmentReady; }

    public Boolean getWasteCleared() { return wasteCleared; }
    public void setWasteCleared(Boolean wasteCleared) { this.wasteCleared = wasteCleared; }

    public String getMissingRequirements() { return missingRequirements; }
    public void setMissingRequirements(String missingRequirements) { this.missingRequirements = missingRequirements; }

    public User getEvaluatedBy() { return evaluatedBy; }
    public void setEvaluatedBy(User evaluatedBy) { this.evaluatedBy = evaluatedBy; }

    public String getEvaluatedByName() { return evaluatedByName; }
    public void setEvaluatedByName(String evaluatedByName) { this.evaluatedByName = evaluatedByName; }

    public LocalDateTime getEvaluatedAt() { return evaluatedAt; }
    public void setEvaluatedAt(LocalDateTime evaluatedAt) { this.evaluatedAt = evaluatedAt; }
}
