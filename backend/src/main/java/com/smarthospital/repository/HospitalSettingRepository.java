package com.smarthospital.repository;

import com.smarthospital.model.HospitalSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface HospitalSettingRepository extends JpaRepository<HospitalSetting, Long> {
    Optional<HospitalSetting> findBySettingKey(String settingKey);
    List<HospitalSetting> findByCategoryOrderBySettingKeyAsc(String category);
    List<HospitalSetting> findAllByOrderByCategoryAscSettingKeyAsc();
}
