package com.smarthospital.repository;

import com.smarthospital.model.Alert;
import com.smarthospital.model.enums.AlertSeverity;
import com.smarthospital.model.enums.AlertStatus;
import com.smarthospital.model.enums.AlertType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AlertRepository extends JpaRepository<Alert, Long> {
    Optional<Alert> findByAlertCode(String alertCode);
    List<Alert> findAllByOrderByCreatedAtDesc();
    List<Alert> findByStatusOrderByCreatedAtDesc(AlertStatus status);
    List<Alert> findBySeverityOrderByCreatedAtDesc(AlertSeverity severity);
    List<Alert> findByAlertTypeOrderByCreatedAtDesc(AlertType alertType);
    List<Alert> findByStatusInOrderByCreatedAtDesc(List<AlertStatus> statuses);
    List<Alert> findByWard_WardIdOrderByCreatedAtDesc(Integer wardId);
    long countByStatus(AlertStatus status);
    long countByStatusIn(List<AlertStatus> statuses);
}
