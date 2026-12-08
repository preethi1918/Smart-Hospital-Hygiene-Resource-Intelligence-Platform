package com.smarthospital.repository;

import com.smarthospital.model.EquipmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EquipmentHistoryRepository extends JpaRepository<EquipmentHistory, Long> {
    List<EquipmentHistory> findByEquipment_EquipmentIdOrderByRecordedAtDesc(Long equipmentId);
    List<EquipmentHistory> findAllByOrderByRecordedAtDesc();
}
