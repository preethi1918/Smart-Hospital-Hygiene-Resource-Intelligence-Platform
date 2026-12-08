package com.smarthospital.repository;

import com.smarthospital.model.WasteBin;
import com.smarthospital.model.enums.WasteCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WasteBinRepository extends JpaRepository<WasteBin, Long> {
    Optional<WasteBin> findByBinCode(String binCode);
    Optional<WasteBin> findByQrCodeIdentifier(String qrCodeIdentifier);
    List<WasteBin> findByWard_WardId(Integer wardId);
    List<WasteBin> findByRoom_RoomId(Long roomId);
    List<WasteBin> findByWasteCategory(WasteCategory wasteCategory);
    List<WasteBin> findAllByOrderByBinIdAsc();
}
