package com.smarthospital.repository;

import com.smarthospital.model.PredictionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PredictionRecordRepository extends JpaRepository<PredictionRecord, Long> {
    List<PredictionRecord> findAllByOrderByGeneratedAtDesc();
    List<PredictionRecord> findTop50ByOrderByGeneratedAtDesc();
    List<PredictionRecord> findByPredictionTypeOrderByGeneratedAtDesc(String predictionType);
    Optional<PredictionRecord> findFirstByPredictionTypeOrderByGeneratedAtDesc(String predictionType);
}
