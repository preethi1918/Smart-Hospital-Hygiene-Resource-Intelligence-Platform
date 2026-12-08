package com.smarthospital.repository;

import com.smarthospital.model.CleaningSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface CleaningScheduleRepository extends JpaRepository<CleaningSchedule, Long> {
    Optional<CleaningSchedule> findByScheduleCode(String scheduleCode);
    List<CleaningSchedule> findByActiveTrueOrderByNextDueAtAsc();
    List<CleaningSchedule> findByWard_WardIdAndActiveTrueOrderByNextDueAtAsc(Integer wardId);
    List<CleaningSchedule> findByRoom_RoomIdAndActiveTrueOrderByNextDueAtAsc(Long roomId);
    List<CleaningSchedule> findByActiveTrueAndNextDueAtBeforeOrderByNextDueAtAsc(LocalDateTime cutoff);
    List<CleaningSchedule> findByIsDeepCleaningTrueAndActiveTrueOrderByNextDueAtAsc();
}
