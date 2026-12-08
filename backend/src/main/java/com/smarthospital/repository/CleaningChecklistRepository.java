package com.smarthospital.repository;

import com.smarthospital.model.CleaningChecklist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CleaningChecklistRepository extends JpaRepository<CleaningChecklist, Long> {
    Optional<CleaningChecklist> findByChecklistCode(String checklistCode);
    Optional<CleaningChecklist> findFirstByTask_TaskIdOrderByCreatedAtDesc(Long taskId);
    Optional<CleaningChecklist> findFirstByCleaningLog_CleaningLogIdOrderByCreatedAtDesc(Long cleaningLogId);
    List<CleaningChecklist> findByRoom_RoomIdOrderByCreatedAtDesc(Long roomId);
    List<CleaningChecklist> findAllByOrderByCreatedAtDesc();
}
