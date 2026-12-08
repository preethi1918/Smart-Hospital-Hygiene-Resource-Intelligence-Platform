package com.smarthospital.repository;

import com.smarthospital.model.RoomReadinessLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RoomReadinessLogRepository extends JpaRepository<RoomReadinessLog, Long> {
    List<RoomReadinessLog> findByRoom_RoomIdOrderByEvaluatedAtDesc(Long roomId);
    Optional<RoomReadinessLog> findFirstByRoom_RoomIdOrderByEvaluatedAtDesc(Long roomId);
    List<RoomReadinessLog> findByWard_WardIdOrderByEvaluatedAtDesc(Integer wardId);
    List<RoomReadinessLog> findTop100ByOrderByEvaluatedAtDesc();
}
