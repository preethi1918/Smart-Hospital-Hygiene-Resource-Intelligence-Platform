package com.smarthospital.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "ward_hygiene_logs")
public class WardHygieneLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "hygiene_log_id")
    private Long hygieneLogId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ward_id", nullable = false)
    private Ward ward;

    @Column(name = "hygiene_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal hygieneScore;

    @Column(name = "cleaning_completion_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal cleaningCompletionRate;

    @Column(name = "pending_cleaning_tasks", nullable = false)
    private Integer pendingCleaningTasks = 0;

    @Column(name = "hygiene_violations", nullable = false)
    private Integer hygieneViolations = 0;

    @Column(name = "linen_availability_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal linenAvailabilityRate;

    @Column(name = "equipment_readiness_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal equipmentReadinessRate;

    @Column(name = "ready_rooms_count", nullable = false)
    private Integer readyRoomsCount = 0;

    @Column(name = "total_rooms_count", nullable = false)
    private Integer totalRoomsCount = 0;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;

    @PrePersist
    protected void onCreate() {
        if (this.recordedAt == null) {
            this.recordedAt = LocalDateTime.now();
        }
    }

    public Long getHygieneLogId() { return hygieneLogId; }
    public void setHygieneLogId(Long hygieneLogId) { this.hygieneLogId = hygieneLogId; }

    public Ward getWard() { return ward; }
    public void setWard(Ward ward) { this.ward = ward; }

    public BigDecimal getHygieneScore() { return hygieneScore; }
    public void setHygieneScore(BigDecimal hygieneScore) { this.hygieneScore = hygieneScore; }

    public BigDecimal getCleaningCompletionRate() { return cleaningCompletionRate; }
    public void setCleaningCompletionRate(BigDecimal cleaningCompletionRate) { this.cleaningCompletionRate = cleaningCompletionRate; }

    public Integer getPendingCleaningTasks() { return pendingCleaningTasks; }
    public void setPendingCleaningTasks(Integer pendingCleaningTasks) { this.pendingCleaningTasks = pendingCleaningTasks; }

    public Integer getHygieneViolations() { return hygieneViolations; }
    public void setHygieneViolations(Integer hygieneViolations) { this.hygieneViolations = hygieneViolations; }

    public BigDecimal getLinenAvailabilityRate() { return linenAvailabilityRate; }
    public void setLinenAvailabilityRate(BigDecimal linenAvailabilityRate) { this.linenAvailabilityRate = linenAvailabilityRate; }

    public BigDecimal getEquipmentReadinessRate() { return equipmentReadinessRate; }
    public void setEquipmentReadinessRate(BigDecimal equipmentReadinessRate) { this.equipmentReadinessRate = equipmentReadinessRate; }

    public Integer getReadyRoomsCount() { return readyRoomsCount; }
    public void setReadyRoomsCount(Integer readyRoomsCount) { this.readyRoomsCount = readyRoomsCount; }

    public Integer getTotalRoomsCount() { return totalRoomsCount; }
    public void setTotalRoomsCount(Integer totalRoomsCount) { this.totalRoomsCount = totalRoomsCount; }

    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }
}
