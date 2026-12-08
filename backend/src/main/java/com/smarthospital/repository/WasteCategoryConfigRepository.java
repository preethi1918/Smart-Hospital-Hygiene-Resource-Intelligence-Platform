package com.smarthospital.repository;

import com.smarthospital.model.WasteCategoryConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WasteCategoryConfigRepository extends JpaRepository<WasteCategoryConfig, Long> {
    Optional<WasteCategoryConfig> findByCategoryCode(String categoryCode);
    List<WasteCategoryConfig> findByActiveTrueOrderByConfigIdAsc();
}
