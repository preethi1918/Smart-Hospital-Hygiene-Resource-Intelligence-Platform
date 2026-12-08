package com.smarthospital.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "waste_category_configs")
public class WasteCategoryConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "config_id")
    private Long configId;

    @Column(name = "category_code", nullable = false, unique = true, length = 60)
    private String categoryCode;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Column(name = "bag_color", nullable = false, length = 50)
    private String bagColor;

    @Column(name = "color_hex", length = 20)
    private String colorHex = "#f59e0b";

    @Column(name = "compliance_standard", length = 150)
    private String complianceStandard = "BMW Management Rules 2016 / OSHA";

    @Column(name = "max_retention_hours", nullable = false)
    private Integer maxRetentionHours = 24;

    @Column(name = "disposal_method", nullable = false, length = 150)
    private String disposalMethod;

    @Column(name = "segregation_instructions", columnDefinition = "TEXT")
    private String segregationInstructions;

    @Column(name = "active", nullable = false)
    private Boolean active = Boolean.TRUE;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public WasteCategoryConfig() {}

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (active == null) active = Boolean.TRUE;
        if (maxRetentionHours == null) maxRetentionHours = 24;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getConfigId() { return configId; }
    public void setConfigId(Long configId) { this.configId = configId; }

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

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
