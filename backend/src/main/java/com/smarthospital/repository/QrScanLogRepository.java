package com.smarthospital.repository;

import com.smarthospital.model.QrScanLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QrScanLogRepository extends JpaRepository<QrScanLog, Long> {
    List<QrScanLog> findAllByOrderByScannedAtDesc();
    List<QrScanLog> findTop50ByOrderByScannedAtDesc();
    List<QrScanLog> findByQrCodeIdentifierOrderByScannedAtDesc(String qrCodeIdentifier);
    List<QrScanLog> findByResourceTypeOrderByScannedAtDesc(String resourceType);
    List<QrScanLog> findByScannedBy_UserIdOrderByScannedAtDesc(Long userId);
}
