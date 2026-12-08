package com.smarthospital.repository;

import com.smarthospital.model.WardHygieneLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WardHygieneLogRepository extends JpaRepository<WardHygieneLog, Long> {
    List<WardHygieneLog> findByWard_WardIdOrderByRecordedAtDesc(Integer wardId);
    Optional<WardHygieneLog> findFirstByWard_WardIdOrderByRecordedAtDesc(Integer wardId);
    List<WardHygieneLog> findByWard_WardIdAndRecordedAtBetweenOrderByRecordedAtAsc(
            Integer wardId, LocalDateTime start, LocalDateTime end);
    List<WardHygieneLog> findAllByOrderByRecordedAtDesc();
}
