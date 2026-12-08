package com.smarthospital.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "qr_scan_logs")
public class QrScanLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "scan_id")
    private Long scanId;

    @Column(name = "qr_code_identifier", nullable = false, length = 150)
    private String qrCodeIdentifier;

    @Column(name = "resource_type", nullable = false, length = 50)
    private String resourceType;

    @Column(name = "resource_id")
    private Long resourceId;

    @Column(name = "action_performed", nullable = false, length = 100)
    private String actionPerformed;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scanned_by_user_id")
    private User scannedBy;

    @Column(name = "scanned_by_name", length = 120)
    private String scannedByName;

    @Column(name = "status_after_scan", length = 80)
    private String statusAfterScan;

    @Column(name = "location_context", length = 150)
    private String locationContext;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "scanned_at", nullable = false)
    private LocalDateTime scannedAt;

    @PrePersist
    protected void onCreate() {
        if (this.scannedAt == null) {
            this.scannedAt = LocalDateTime.now();
        }
    }

    public Long getScanId() { return scanId; }
    public void setScanId(Long scanId) { this.scanId = scanId; }

    public String getQrCodeIdentifier() { return qrCodeIdentifier; }
    public void setQrCodeIdentifier(String qrCodeIdentifier) { this.qrCodeIdentifier = qrCodeIdentifier; }

    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }

    public Long getResourceId() { return resourceId; }
    public void setResourceId(Long resourceId) { this.resourceId = resourceId; }

    public String getActionPerformed() { return actionPerformed; }
    public void setActionPerformed(String actionPerformed) { this.actionPerformed = actionPerformed; }

    public User getScannedBy() { return scannedBy; }
    public void setScannedBy(User scannedBy) { this.scannedBy = scannedBy; }

    public String getScannedByName() { return scannedByName; }
    public void setScannedByName(String scannedByName) { this.scannedByName = scannedByName; }

    public String getStatusAfterScan() { return statusAfterScan; }
    public void setStatusAfterScan(String statusAfterScan) { this.statusAfterScan = statusAfterScan; }

    public String getLocationContext() { return locationContext; }
    public void setLocationContext(String locationContext) { this.locationContext = locationContext; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public LocalDateTime getScannedAt() { return scannedAt; }
    public void setScannedAt(LocalDateTime scannedAt) { this.scannedAt = scannedAt; }
}
