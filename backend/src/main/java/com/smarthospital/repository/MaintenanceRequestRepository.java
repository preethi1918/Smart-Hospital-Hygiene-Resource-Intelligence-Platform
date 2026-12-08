package com.smarthospital.repository;

import com.smarthospital.model.MaintenanceRequest;
import com.smarthospital.model.enums.MaintenancePriority;
import com.smarthospital.model.enums.MaintenanceRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MaintenanceRequestRepository extends JpaRepository<MaintenanceRequest, Long> {
    Optional<MaintenanceRequest> findByRequestCode(String requestCode);
    List<MaintenanceRequest> findAllByOrderByCreatedAtDesc();
    List<MaintenanceRequest> findByStatusOrderByCreatedAtDesc(MaintenanceRequestStatus status);
    List<MaintenanceRequest> findByPriorityOrderByCreatedAtDesc(MaintenancePriority priority);
    List<MaintenanceRequest> findByEquipment_EquipmentIdOrderByCreatedAtDesc(Long equipmentId);
    List<MaintenanceRequest> findByWard_WardIdOrderByCreatedAtDesc(Integer wardId);
    List<MaintenanceRequest> findByAssignedTo_UserIdOrderByCreatedAtDesc(Long userId);
    long countByStatusIn(List<MaintenanceRequestStatus> statuses);
}
