package com.smarthospital.service;

import com.smarthospital.dto.QrActionRequest;
import com.smarthospital.dto.QrGenerateRequest;
import com.smarthospital.dto.QrRegenerateRequest;
import com.smarthospital.dto.QrResourceResponse;
import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class QrCodeService {

    private static final Logger logger = LoggerFactory.getLogger(QrCodeService.class);

    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final LinenRepository linenRepository;
    private final LinenHistoryRepository linenHistoryRepository;
    private final EquipmentRepository equipmentRepository;
    private final WasteLogRepository wasteLogRepository;
    private final AuditLogRepository auditLogRepository;

    @Autowired(required = false)
    private WasteBinRepository wasteBinRepository;
    @Autowired(required = false)
    private CleaningLogRepository cleaningLogRepository;
    @Autowired(required = false)
    private EquipmentHistoryRepository equipmentHistoryRepository;
    @Autowired(required = false)
    private MaintenanceRequestRepository maintenanceRequestRepository;
    @Autowired(required = false)
    private QrScanLogRepository qrScanLogRepository;
    @Autowired(required = false)
    private UserRepository userRepository;
    @Autowired(required = false)
    private AuditService auditService;

    public QrCodeService(RoomRepository roomRepository,
                         BedRepository bedRepository,
                         LinenRepository linenRepository,
                         LinenHistoryRepository linenHistoryRepository,
                         EquipmentRepository equipmentRepository,
                         WasteLogRepository wasteLogRepository,
                         AuditLogRepository auditLogRepository) {
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.linenRepository = linenRepository;
        this.linenHistoryRepository = linenHistoryRepository;
        this.equipmentRepository = equipmentRepository;
        this.wasteLogRepository = wasteLogRepository;
        this.auditLogRepository = auditLogRepository;
    }

    private String getCurrentStaff() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !auth.getName().equals("anonymousUser")) {
            return auth.getName();
        }
        return "Clinical Administrator";
    }

    @Transactional(readOnly = true)
    public List<QrResourceResponse> getAllResources(String typeFilter, String searchKeyword) {
        List<QrResourceResponse> all = new ArrayList<>();
        String filter = typeFilter != null ? typeFilter.trim().toUpperCase() : "ALL";
        String kw = searchKeyword != null ? searchKeyword.trim().toLowerCase() : "";

        // 1. Rooms
        if (filter.equals("ALL") || filter.equals("ROOM")) {
            roomRepository.findAll().forEach(room -> {
                Map<String, Object> details = new HashMap<>();
                details.put("airflowType", room.getAirflowType() != null ? room.getAirflowType().name() : null);
                details.put("readinessStatus", room.getReadinessStatus() != null ? room.getReadinessStatus().name() : null);
                details.put("roomNumber", room.getRoomNumber());
                String wardName = room.getWard() != null ? room.getWard().getName() : "Hospital Core";

                all.add(new QrResourceResponse(
                        "ROOM",
                        room.getRoomId(),
                        room.getQrCodeIdentifier() != null ? room.getQrCodeIdentifier() : "ROOM-" + room.getRoomNumber(),
                        "Room " + room.getRoomNumber(),
                        wardName + " - Suite " + room.getRoomNumber(),
                        wardName,
                        room.getReadinessStatus() != null ? room.getReadinessStatus().name() : "AVAILABLE",
                        room.getRoomType() != null ? room.getRoomType().name() : "PATIENT_ROOM",
                        room.getLastCleanedAt() != null ? room.getLastCleanedAt().toString() : null,
                        details,
                        room.getUpdatedAt()
                ));
            });
        }

        // 2. Beds
        if (filter.equals("ALL") || filter.equals("BED")) {
            bedRepository.findAll().forEach(bed -> {
                Map<String, Object> details = new HashMap<>();
                details.put("bedNumber", bed.getBedNumber());
                details.put("bedType", bed.getBedType() != null ? bed.getBedType().name() : null);
                details.put("operationalStatus", bed.getOperationalStatus() != null ? bed.getOperationalStatus().name() : null);
                String roomNum = bed.getRoom() != null ? bed.getRoom().getRoomNumber() : "Unknown";
                String wardName = bed.getRoom() != null && bed.getRoom().getWard() != null ? bed.getRoom().getWard().getName() : "Hospital Core";

                all.add(new QrResourceResponse(
                        "BED",
                        bed.getBedId(),
                        bed.getQrCodeIdentifier() != null ? bed.getQrCodeIdentifier() : "BED-" + bed.getBedNumber(),
                        "Bed " + bed.getBedNumber(),
                        "Room " + roomNum + " (Ward: " + wardName + ")",
                        wardName,
                        bed.getOperationalStatus() != null ? bed.getOperationalStatus().name() : "VACANT_CLEAN",
                        bed.getBedType() != null ? bed.getBedType().name() : "STANDARD",
                        bed.getLastBedsheetChangeAt() != null ? bed.getLastBedsheetChangeAt().toString() : null,
                        details,
                        bed.getUpdatedAt()
                ));
            });
        }

        // 3. Linen
        if (filter.equals("ALL") || filter.equals("LINEN")) {
            linenRepository.findAll().forEach(linen -> {
                Map<String, Object> details = new HashMap<>();
                details.put("linenCode", linen.getLinenCode());
                details.put("linenType", linen.getLinenType() != null ? linen.getLinenType().name() : null);
                details.put("washCycleCount", linen.getWashCycleCount());
                details.put("maxWashCycles", linen.getMaxWashCycles());
                details.put("damageStatus", linen.getDamageStatus() != null ? linen.getDamageStatus().name() : "NONE");
                details.put("assignedBed", linen.getAssignedBed() != null ? linen.getAssignedBed().getBedNumber() : null);

                String qrCode = linen.getRfidTagOrBarcode() != null && !linen.getRfidTagOrBarcode().trim().isEmpty() 
                        ? linen.getRfidTagOrBarcode() 
                        : (linen.getLinenCode() != null ? linen.getLinenCode() : "LINEN-" + linen.getLinenId());

                all.add(new QrResourceResponse(
                        "LINEN",
                        linen.getLinenId(),
                        qrCode,
                        (linen.getLinenType() != null ? linen.getLinenType().name().replace('_', ' ') : "Linen") + " [" + linen.getLinenCode() + "]",
                        linen.getCurrentLocation(),
                        linen.getAssignedWard() != null ? linen.getAssignedWard().getName() : "Linen Logistics",
                        linen.getStatus() != null ? linen.getStatus().name() : "CLEAN",
                        linen.getLinenType() != null ? linen.getLinenType().name() : "BEDSHEET",
                        linen.getLastWashedDate() != null ? linen.getLastWashedDate().toString() : null,
                        details,
                        linen.getUpdatedAt()
                ));
            });
        }

        // 4. Equipment
        if (filter.equals("ALL") || filter.equals("EQUIPMENT")) {
            equipmentRepository.findAll().forEach(equip -> {
                Map<String, Object> details = new HashMap<>();
                details.put("equipmentCode", equip.getEquipmentCode());
                details.put("serialNumber", equip.getSerialNumber());
                details.put("category", equip.getCategory() != null ? equip.getCategory().name() : null);
                details.put("nextMaintenanceDue", equip.getNextMaintenanceDue() != null ? equip.getNextMaintenanceDue().toString() : null);

                String loc = equip.getCurrentRoom() != null ? "Room " + equip.getCurrentRoom().getRoomNumber()
                        : (equip.getCurrentWard() != null ? equip.getCurrentWard().getName() : "Biomedical Engineering Pool");
                String ward = equip.getCurrentWard() != null ? equip.getCurrentWard().getName() : "Central Depot";

                all.add(new QrResourceResponse(
                        "EQUIPMENT",
                        equip.getEquipmentId(),
                        equip.getQrCodeIdentifier() != null ? equip.getQrCodeIdentifier() : "EQUIP-" + equip.getEquipmentCode(),
                        equip.getName(),
                        loc,
                        ward,
                        equip.getOperationalStatus() != null ? equip.getOperationalStatus().name() : "AVAILABLE_STERILE",
                        equip.getCategory() != null ? equip.getCategory().name() : "EQUIPMENT",
                        equip.getLastMaintenanceDate() != null ? equip.getLastMaintenanceDate().toString() : null,
                        details,
                        equip.getUpdatedAt()
                ));
            });
        }

        // 5. Waste Bins (DB-backed)
        if ((filter.equals("ALL") || filter.equals("WASTE_BIN")) && wasteBinRepository != null) {
            wasteBinRepository.findAllByOrderByBinIdAsc().forEach(bin -> {
                Map<String, Object> details = new HashMap<>();
                details.put("binCode", bin.getBinCode());
                details.put("category", bin.getWasteCategory().name());
                details.put("fillPct", bin.getFillPercentage());
                details.put("capacity", bin.getCapacityKg() + "kg");
                details.put("currentWeightKg", bin.getCurrentWeightKg());

                all.add(new QrResourceResponse(
                        "WASTE_BIN",
                        bin.getBinId(),
                        bin.getQrCodeIdentifier(),
                        bin.getBinName(),
                        bin.getLocationName() != null ? bin.getLocationName() : "Bio-Hazard Logistics",
                        bin.getWard() != null ? bin.getWard().getName() : "Bio-Hazard Logistics",
                        bin.getStatus(),
                        bin.getWasteCategory().name(),
                        bin.getLastEmptiedAt() != null ? bin.getLastEmptiedAt().toLocalDate().toString() : null,
                        details,
                        bin.getUpdatedAt()
                ));
            });
        }

        // Apply keyword filter if present
        if (!kw.isEmpty()) {
            return all.stream().filter(r ->
                    (r.getQrCodeIdentifier() != null && r.getQrCodeIdentifier().toLowerCase().contains(kw)) ||
                    (r.getResourceName() != null && r.getResourceName().toLowerCase().contains(kw)) ||
                    (r.getLocation() != null && r.getLocation().toLowerCase().contains(kw)) ||
                    (r.getResourceType() != null && r.getResourceType().toLowerCase().contains(kw)) ||
                    (r.getStatus() != null && r.getStatus().toLowerCase().contains(kw))
            ).collect(Collectors.toList());
        }

        return all;
    }

    @Transactional
    public QrResourceResponse lookupByQrCode(String qrCode) {
        QrResourceResponse res = resolveByQrCode(qrCode);
        recordQrScan(res.getQrCodeIdentifier(), res.getResourceType(), res.getResourceId(),
                "SCAN_LOOKUP", res.getStatus(), res.getLocation(), "QR code scanned and identified");
        return res;
    }

    private QrResourceResponse resolveByQrCode(String qrCode) {
        if (qrCode == null || qrCode.trim().isEmpty()) {
            throw new IllegalArgumentException("QR code identifier cannot be empty");
        }
        String cleanCode = qrCode.trim();

        // 1. Check Room
        Optional<Room> roomOpt = roomRepository.findByQrCodeIdentifier(cleanCode);
        if (roomOpt.isEmpty()) {
            // Also check room number directly
            roomOpt = roomRepository.findAll().stream()
                    .filter(r -> r.getRoomNumber().equalsIgnoreCase(cleanCode) || ("ROOM-" + r.getRoomNumber()).equalsIgnoreCase(cleanCode))
                    .findFirst();
        }
        if (roomOpt.isPresent()) {
            Room room = roomOpt.get();
            Map<String, Object> details = new HashMap<>();
            details.put("airflowType", room.getAirflowType() != null ? room.getAirflowType().name() : null);
            details.put("readinessStatus", room.getReadinessStatus() != null ? room.getReadinessStatus().name() : null);
            details.put("roomNumber", room.getRoomNumber());
            String wardName = room.getWard() != null ? room.getWard().getName() : "Hospital Core";

            return new QrResourceResponse(
                    "ROOM",
                    room.getRoomId(),
                    room.getQrCodeIdentifier() != null ? room.getQrCodeIdentifier() : cleanCode,
                    "Room " + room.getRoomNumber(),
                    wardName + " - Suite " + room.getRoomNumber(),
                    wardName,
                    room.getReadinessStatus() != null ? room.getReadinessStatus().name() : "AVAILABLE",
                    room.getRoomType() != null ? room.getRoomType().name() : "PATIENT_ROOM",
                    room.getLastCleanedAt() != null ? room.getLastCleanedAt().toString() : null,
                    details,
                    room.getUpdatedAt()
            );
        }

        // 2. Check Bed
        Optional<Bed> bedOpt = bedRepository.findByQrCodeIdentifier(cleanCode);
        if (bedOpt.isEmpty()) {
            bedOpt = bedRepository.findAll().stream()
                    .filter(b -> b.getBedNumber().equalsIgnoreCase(cleanCode) || ("BED-" + b.getBedNumber()).equalsIgnoreCase(cleanCode))
                    .findFirst();
        }
        if (bedOpt.isPresent()) {
            Bed bed = bedOpt.get();
            Map<String, Object> details = new HashMap<>();
            details.put("bedNumber", bed.getBedNumber());
            details.put("bedType", bed.getBedType() != null ? bed.getBedType().name() : null);
            details.put("operationalStatus", bed.getOperationalStatus() != null ? bed.getOperationalStatus().name() : null);
            String roomNum = bed.getRoom() != null ? bed.getRoom().getRoomNumber() : "Unknown";
            String wardName = bed.getRoom() != null && bed.getRoom().getWard() != null ? bed.getRoom().getWard().getName() : "Hospital Core";

            return new QrResourceResponse(
                    "BED",
                    bed.getBedId(),
                    bed.getQrCodeIdentifier() != null ? bed.getQrCodeIdentifier() : cleanCode,
                    "Bed " + bed.getBedNumber(),
                    "Room " + roomNum + " (" + wardName + ")",
                    wardName,
                    bed.getOperationalStatus() != null ? bed.getOperationalStatus().name() : "VACANT_CLEAN",
                    bed.getBedType() != null ? bed.getBedType().name() : "STANDARD",
                    bed.getLastBedsheetChangeAt() != null ? bed.getLastBedsheetChangeAt().toString() : null,
                    details,
                    bed.getUpdatedAt()
            );
        }

        // 3. Check Linen
        Optional<Linen> linenOpt = linenRepository.findAll().stream()
                .filter(l -> (l.getRfidTagOrBarcode() != null && l.getRfidTagOrBarcode().equalsIgnoreCase(cleanCode)) ||
                             (l.getLinenCode() != null && l.getLinenCode().equalsIgnoreCase(cleanCode)) ||
                             ("LINEN-" + l.getLinenId()).equalsIgnoreCase(cleanCode))
                .findFirst();
        if (linenOpt.isPresent()) {
            Linen linen = linenOpt.get();
            Map<String, Object> details = new HashMap<>();
            details.put("linenCode", linen.getLinenCode());
            details.put("linenType", linen.getLinenType() != null ? linen.getLinenType().name() : null);
            details.put("washCycleCount", linen.getWashCycleCount());
            details.put("maxWashCycles", linen.getMaxWashCycles());
            details.put("damageStatus", linen.getDamageStatus() != null ? linen.getDamageStatus().name() : "NONE");
            details.put("assignedBed", linen.getAssignedBed() != null ? linen.getAssignedBed().getBedNumber() : null);

            return new QrResourceResponse(
                    "LINEN",
                    linen.getLinenId(),
                    linen.getRfidTagOrBarcode() != null ? linen.getRfidTagOrBarcode() : linen.getLinenCode(),
                    (linen.getLinenType() != null ? linen.getLinenType().name().replace('_', ' ') : "Linen") + " [" + linen.getLinenCode() + "]",
                    linen.getCurrentLocation(),
                    linen.getAssignedWard() != null ? linen.getAssignedWard().getName() : "Linen Logistics",
                    linen.getStatus() != null ? linen.getStatus().name() : "CLEAN",
                    linen.getLinenType() != null ? linen.getLinenType().name() : "BEDSHEET",
                    linen.getLastWashedDate() != null ? linen.getLastWashedDate().toString() : null,
                    details,
                    linen.getUpdatedAt()
            );
        }

        // 4. Check Equipment
        Optional<Equipment> equipOpt = equipmentRepository.findByQrCodeIdentifier(cleanCode);
        if (equipOpt.isEmpty()) {
            equipOpt = equipmentRepository.findAll().stream()
                    .filter(e -> (e.getEquipmentCode() != null && e.getEquipmentCode().equalsIgnoreCase(cleanCode)) ||
                                 (e.getSerialNumber() != null && e.getSerialNumber().equalsIgnoreCase(cleanCode)) ||
                                 ("EQUIP-" + e.getEquipmentCode()).equalsIgnoreCase(cleanCode))
                    .findFirst();
        }
        if (equipOpt.isPresent()) {
            Equipment equip = equipOpt.get();
            Map<String, Object> details = new HashMap<>();
            details.put("equipmentCode", equip.getEquipmentCode());
            details.put("serialNumber", equip.getSerialNumber());
            details.put("category", equip.getCategory() != null ? equip.getCategory().name() : null);
            details.put("nextMaintenanceDue", equip.getNextMaintenanceDue() != null ? equip.getNextMaintenanceDue().toString() : null);

            String loc = equip.getCurrentRoom() != null ? "Room " + equip.getCurrentRoom().getRoomNumber()
                    : (equip.getCurrentWard() != null ? equip.getCurrentWard().getName() : "Biomedical Engineering Pool");

            return new QrResourceResponse(
                    "EQUIPMENT",
                    equip.getEquipmentId(),
                    equip.getQrCodeIdentifier() != null ? equip.getQrCodeIdentifier() : cleanCode,
                    equip.getName(),
                    loc,
                    equip.getCurrentWard() != null ? equip.getCurrentWard().getName() : "Central Depot",
                    equip.getOperationalStatus() != null ? equip.getOperationalStatus().name() : "AVAILABLE_STERILE",
                    equip.getCategory() != null ? equip.getCategory().name() : "EQUIPMENT",
                    equip.getLastMaintenanceDate() != null ? equip.getLastMaintenanceDate().toString() : null,
                    details,
                    equip.getUpdatedAt()
            );
        }

        // 5. Check Waste Bin Registry (DB-backed)
        if (wasteBinRepository != null) {
            Optional<WasteBin> binOpt = wasteBinRepository.findByQrCodeIdentifier(cleanCode);
            if (binOpt.isEmpty()) {
                binOpt = wasteBinRepository.findByBinCode(cleanCode);
            }
            if (binOpt.isPresent()) {
                WasteBin bin = binOpt.get();
                Map<String, Object> details = new HashMap<>();
                details.put("binCode", bin.getBinCode());
                details.put("category", bin.getWasteCategory().name());
                details.put("fillPct", bin.getFillPercentage());
                details.put("capacity", bin.getCapacityKg() + "kg");
                details.put("currentWeightKg", bin.getCurrentWeightKg());

                return new QrResourceResponse(
                        "WASTE_BIN",
                        bin.getBinId(),
                        bin.getQrCodeIdentifier(),
                        bin.getBinName(),
                        bin.getLocationName() != null ? bin.getLocationName() : "Bio-Hazard Logistics",
                        bin.getWard() != null ? bin.getWard().getName() : "Bio-Hazard Logistics",
                        bin.getStatus(),
                        bin.getWasteCategory().name(),
                        bin.getLastEmptiedAt() != null ? bin.getLastEmptiedAt().toLocalDate().toString() : null,
                        details,
                        bin.getUpdatedAt()
                );
            }
        }

        throw new ResourceNotFoundException("No registered hospital resource found matching QR identifier: '" + cleanCode + "'.");
    }

    @Transactional
    public QrResourceResponse generateQrCode(QrGenerateRequest request) {
        String type = request.getResourceType().trim().toUpperCase();
        Long id = request.getResourceId();

        switch (type) {
            case "ROOM": {
                Room room = roomRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + id));
                String code = request.getQrCodeIdentifier() != null && !request.getQrCodeIdentifier().trim().isEmpty()
                        ? request.getQrCodeIdentifier().trim() : "ROOM-" + room.getRoomNumber();
                room.setQrCodeIdentifier(code);
                roomRepository.save(room);
                logger.info("Generated QR code '{}' for Room {}", code, room.getRoomNumber());
                return lookupByQrCode(code);
            }
            case "BED": {
                Bed bed = bedRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Bed not found with ID: " + id));
                String code = request.getQrCodeIdentifier() != null && !request.getQrCodeIdentifier().trim().isEmpty()
                        ? request.getQrCodeIdentifier().trim() : "BED-" + bed.getBedNumber();
                bed.setQrCodeIdentifier(code);
                bedRepository.save(bed);
                logger.info("Generated QR code '{}' for Bed {}", code, bed.getBedNumber());
                return lookupByQrCode(code);
            }
            case "LINEN": {
                Linen linen = linenRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Linen not found with ID: " + id));
                String code = request.getQrCodeIdentifier() != null && !request.getQrCodeIdentifier().trim().isEmpty()
                        ? request.getQrCodeIdentifier().trim() : "LINEN-" + (linen.getLinenCode() != null ? linen.getLinenCode() : linen.getLinenId());
                linen.setRfidTagOrBarcode(code);
                linenRepository.save(linen);
                logger.info("Generated QR code '{}' for Linen {}", code, linen.getLinenCode());
                return lookupByQrCode(code);
            }
            case "EQUIPMENT": {
                Equipment equip = equipmentRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with ID: " + id));
                String code = request.getQrCodeIdentifier() != null && !request.getQrCodeIdentifier().trim().isEmpty()
                        ? request.getQrCodeIdentifier().trim() : "EQUIP-" + equip.getEquipmentCode();
                equip.setQrCodeIdentifier(code);
                equipmentRepository.save(equip);
                logger.info("Generated QR code '{}' for Equipment {}", code, equip.getEquipmentCode());
                return lookupByQrCode(code);
            }
            case "WASTE_BIN": {
                String code = request.getQrCodeIdentifier() != null && !request.getQrCodeIdentifier().trim().isEmpty()
                        ? request.getQrCodeIdentifier().trim() : "BIN-" + System.currentTimeMillis() % 10000;
                if (wasteBinRepository != null && wasteBinRepository.findByQrCodeIdentifier(code).isEmpty()) {
                    WasteBin bin = new WasteBin();
                    bin.setBinCode(code);
                    bin.setQrCodeIdentifier(code);
                    bin.setBinName("Bio-Hazard Container (" + code + ")");
                    bin.setLocationName("Central Bio-Waste Depot");
                    bin.setWasteCategory(WasteCategory.YELLOW_INFECTIOUS);
                    bin.setCapacityKg(new BigDecimal("20.00"));
                    bin.setCurrentWeightKg(BigDecimal.ZERO);
                    bin.setFillPercentage(0);
                    bin.setStatus("ACTIVE_NORMAL");
                    wasteBinRepository.save(bin);
                }
                logger.info("Registered waste bin QR code '{}'", code);
                return resolveByQrCode(code);
            }
            default:
                throw new IllegalArgumentException("Unsupported resource type: " + type + ". Supported: ROOM, BED, LINEN, EQUIPMENT, WASTE_BIN");
        }
    }

    @Transactional
    public QrResourceResponse regenerateQrCode(QrRegenerateRequest request) {
        String type = request.getResourceType().trim().toUpperCase();
        Long id = request.getResourceId();
        String staff = getCurrentStaff();
        String reason = request.getReason() != null ? request.getReason() : "Administrative label replacement / re-tagging";

        switch (type) {
            case "ROOM": {
                Room room = roomRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + id));
                String oldCode = room.getQrCodeIdentifier();
                String newCode = request.getNewQrCodeIdentifier() != null && !request.getNewQrCodeIdentifier().trim().isEmpty()
                        ? request.getNewQrCodeIdentifier().trim() 
                        : "ROOM-" + room.getRoomNumber() + "-R" + (System.currentTimeMillis() % 1000);
                room.setQrCodeIdentifier(newCode);
                roomRepository.save(room);
                logger.info("Staff '{}' regenerated QR code for Room {} from '{}' to '{}' [Reason: {}]",
                        staff, room.getRoomNumber(), oldCode, newCode, reason);
                return lookupByQrCode(newCode);
            }
            case "BED": {
                Bed bed = bedRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Bed not found with ID: " + id));
                String oldCode = bed.getQrCodeIdentifier();
                String newCode = request.getNewQrCodeIdentifier() != null && !request.getNewQrCodeIdentifier().trim().isEmpty()
                        ? request.getNewQrCodeIdentifier().trim() 
                        : "BED-" + bed.getBedNumber() + "-R" + (System.currentTimeMillis() % 1000);
                bed.setQrCodeIdentifier(newCode);
                bedRepository.save(bed);
                logger.info("Staff '{}' regenerated QR code for Bed {} from '{}' to '{}' [Reason: {}]",
                        staff, bed.getBedNumber(), oldCode, newCode, reason);
                return lookupByQrCode(newCode);
            }
            case "LINEN": {
                Linen linen = linenRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Linen not found with ID: " + id));
                String oldCode = linen.getRfidTagOrBarcode();
                String newCode = request.getNewQrCodeIdentifier() != null && !request.getNewQrCodeIdentifier().trim().isEmpty()
                        ? request.getNewQrCodeIdentifier().trim() 
                        : "LINEN-" + linen.getLinenId() + "-R" + (System.currentTimeMillis() % 1000);
                linen.setRfidTagOrBarcode(newCode);
                linenRepository.save(linen);
                logger.info("Staff '{}' regenerated QR code for Linen {} from '{}' to '{}' [Reason: {}]",
                        staff, linen.getLinenCode(), oldCode, newCode, reason);
                return lookupByQrCode(newCode);
            }
            case "EQUIPMENT": {
                Equipment equip = equipmentRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with ID: " + id));
                String oldCode = equip.getQrCodeIdentifier();
                String newCode = request.getNewQrCodeIdentifier() != null && !request.getNewQrCodeIdentifier().trim().isEmpty()
                        ? request.getNewQrCodeIdentifier().trim() 
                        : "EQUIP-" + equip.getEquipmentCode() + "-R" + (System.currentTimeMillis() % 1000);
                equip.setQrCodeIdentifier(newCode);
                equipmentRepository.save(equip);
                logger.info("Staff '{}' regenerated QR code for Equipment {} from '{}' to '{}' [Reason: {}]",
                        staff, equip.getEquipmentCode(), oldCode, newCode, reason);
                return lookupByQrCode(newCode);
            }
            case "WASTE_BIN": {
                String newCode = request.getNewQrCodeIdentifier() != null && !request.getNewQrCodeIdentifier().trim().isEmpty()
                        ? request.getNewQrCodeIdentifier().trim()
                        : "BIN-" + (System.currentTimeMillis() % 100000);
                if (wasteBinRepository != null) {
                    WasteBin bin = id != null ? wasteBinRepository.findById(id).orElse(null) : null;
                    if (bin != null) {
                        bin.setQrCodeIdentifier(newCode);
                        wasteBinRepository.save(bin);
                    } else {
                        WasteBin created = new WasteBin();
                        created.setBinCode(newCode);
                        created.setQrCodeIdentifier(newCode);
                        created.setBinName("Bio-Hazard Container (" + newCode + ")");
                        created.setLocationName("Central Bio-Waste Depot");
                        created.setWasteCategory(WasteCategory.YELLOW_INFECTIOUS);
                        created.setCapacityKg(new BigDecimal("20.00"));
                        created.setStatus("ACTIVE_NORMAL");
                        wasteBinRepository.save(created);
                    }
                }
                logger.info("Staff '{}' regenerated Waste Bin QR to '{}' [Reason: {}]", staff, newCode, reason);
                return resolveByQrCode(newCode);
            }
            default:
                throw new IllegalArgumentException("Unsupported resource type: " + type);
        }
    }

    @Transactional
    public QrResourceResponse executeAction(QrActionRequest request) {
        if (request.getQrCodeIdentifier() == null || request.getQrCodeIdentifier().trim().isEmpty()) {
            throw new IllegalArgumentException("QR code identifier is required");
        }
        String code = request.getQrCodeIdentifier().trim();
        String action = request.getAction() != null ? request.getAction().trim().toUpperCase() : "VIEW";
        String staff = getCurrentStaff();
        String notes = request.getNotes() != null ? request.getNotes().trim() : "";

        // First find what resource this is
        QrResourceResponse initial = resolveByQrCode(code);
        String type = initial.getResourceType();
        QrResourceResponse updated;

        switch (type) {
            case "BED": {
                Bed bed = bedRepository.findById(initial.getResourceId())
                        .orElseThrow(() -> new ResourceNotFoundException("Bed not found with ID: " + initial.getResourceId()));

                if (action.equals("CLEAN_BED")) {
                    bed.setOperationalStatus(OperationalStatus.VACANT_CLEAN);
                    bed.setLastBedsheetChangeAt(LocalDateTime.now());
                    bed.setCurrentOccupancyReference(null);
                    logger.info("Staff '{}' marked Bed {} as CLEAN_BED (VACANT_CLEAN)", staff, bed.getBedNumber());
                } else if (action.equals("CHANGE_LINEN")) {
                    bed.setLastBedsheetChangeAt(LocalDateTime.now());
                    if (request.getRelatedResourceId() != null) {
                        linenRepository.findById(request.getRelatedResourceId()).ifPresent(linen -> {
                            linen.setAssignedBed(bed);
                            linen.setStatus(LinenStatus.IN_USE);
                            linenRepository.save(linen);
                        });
                    }
                    logger.info("Staff '{}' performed CHANGE_LINEN on Bed {}", staff, bed.getBedNumber());
                } else if (action.equals("REPORT_ISSUE")) {
                    bed.setOperationalStatus(OperationalStatus.MAINTENANCE_OUT_OF_SERVICE);
                    logger.info("Staff '{}' reported issue on Bed {}: {}", staff, bed.getBedNumber(), notes);
                } else if (action.equals("OCCUPY_BED")) {
                    bed.setOperationalStatus(OperationalStatus.OCCUPIED);
                    bed.setCurrentOccupancyReference("PT-" + (System.currentTimeMillis() % 10000));
                    logger.info("Staff '{}' marked Bed {} as OCCUPIED", staff, bed.getBedNumber());
                } else if (request.getTargetStatus() != null) {
                    try {
                        bed.setOperationalStatus(OperationalStatus.valueOf(request.getTargetStatus().trim().toUpperCase()));
                    } catch (Exception ignored) {}
                }
                bedRepository.save(bed);
                updated = resolveByQrCode(code);
                break;
            }
            case "ROOM": {
                Room room = roomRepository.findById(initial.getResourceId())
                        .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + initial.getResourceId()));

                if (action.equals("COMPLETE_ROOM_CLEANING") || action.equals("COMPLETE_CLEANING")) {
                    room.setReadinessStatus(ReadinessStatus.READY_FOR_USE);
                    room.setLastCleanedAt(LocalDateTime.now());
                    room.setLastDisinfectedAt(LocalDateTime.now());
                    logger.info("Staff '{}' completed cleaning protocol for Room {}", staff, room.getRoomNumber());
                } else if (action.equals("START_DISINFECTION")) {
                    room.setReadinessStatus(ReadinessStatus.DISINFECTION_IN_PROGRESS);
                    logger.info("Staff '{}' started disinfection in Room {}", staff, room.getRoomNumber());
                } else if (action.equals("REPORT_ISSUE")) {
                    room.setReadinessStatus(ReadinessStatus.MAINTENANCE_REQUIRED);
                    logger.info("Staff '{}' reported issue in Room {}: {}", staff, room.getRoomNumber(), notes);
                } else if (request.getTargetStatus() != null) {
                    try {
                        room.setReadinessStatus(ReadinessStatus.valueOf(request.getTargetStatus().trim().toUpperCase()));
                    } catch (Exception ignored) {}
                }
                roomRepository.save(room);
                updated = resolveByQrCode(code);
                break;
            }
            case "LINEN": {
                Linen linen = linenRepository.findById(initial.getResourceId())
                        .orElseThrow(() -> new ResourceNotFoundException("Linen not found with ID: " + initial.getResourceId()));
                LinenStatus prevStatus = linen.getStatus();
                String prevLoc = linen.getCurrentLocation();

                if (action.equals("SEND_TO_LAUNDRY")) {
                    linen.setStatus(LinenStatus.IN_LAUNDRY);
                    linen.setCurrentLocation("Central Laundry Logistics");
                    linen.setAssignedBed(null);
                    logger.info("Staff '{}' sent Linen {} to laundry", staff, linen.getLinenCode());
                } else if (action.equals("MARK_CHANGED") || action.equals("MARK_LINEN_CHANGED")) {
                    if (linen.getStatus() == LinenStatus.IN_USE) {
                        linen.setStatus(LinenStatus.DUE_FOR_CHANGE);
                    } else {
                        linen.setStatus(LinenStatus.IN_USE);
                    }
                    logger.info("Staff '{}' marked Linen {} as changed (Status: {})", staff, linen.getLinenCode(), linen.getStatus());
                } else if (action.equals("RECORD_WASH")) {
                    linen.setWashCycleCount((linen.getWashCycleCount() != null ? linen.getWashCycleCount() : 0) + 1);
                    linen.setLastWashedDate(LocalDate.now());
                    linen.setStatus(LinenStatus.CLEAN);
                    linen.setCurrentLocation("Central Linen Supply Bay");
                    logger.info("Staff '{}' recorded wash cycle for Linen {}", staff, linen.getLinenCode());
                } else if (action.equals("REPORT_ISSUE") || action.equals("REPORT_DAMAGE")) {
                    linen.setStatus(LinenStatus.DAMAGED);
                    linen.setDamageStatus(DamageStatus.TORN);
                    logger.info("Staff '{}' reported damage on Linen {}: {}", staff, linen.getLinenCode(), notes);
                } else if (request.getTargetStatus() != null) {
                    try {
                        linen.setStatus(LinenStatus.valueOf(request.getTargetStatus().trim().toUpperCase()));
                    } catch (Exception ignored) {}
                }
                linenRepository.save(linen);
                linenHistoryRepository.save(new LinenHistory(
                        linen,
                        action,
                        prevStatus,
                        linen.getStatus(),
                        prevLoc,
                        linen.getCurrentLocation(),
                        linen.getAssignedBed() != null ? linen.getAssignedBed().getBedNumber() : null,
                        linen.getWashCycleCount(),
                        staff,
                        notes.isEmpty() ? "Updated via QR workflow action " + action : notes
                ));
                updated = resolveByQrCode(code);
                break;
            }
            case "EQUIPMENT": {
                Equipment equip = equipmentRepository.findById(initial.getResourceId())
                        .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with ID: " + initial.getResourceId()));
                EquipmentStatus prevSt = equip.getStatus();
                EquipmentCondition prevCond = equip.getCondition();
                if (action.equals("MARK_STERILE") || action.equals("COMPLETE_CLEANING")) {
                    equip.setStatus(EquipmentStatus.AVAILABLE);
                    equip.setOperationalStatus(OperationalStatus.AVAILABLE_STERILE);
                } else if (action.equals("REPORT_ISSUE")) {
                    equip.setStatus(EquipmentStatus.MAINTENANCE);
                    equip.setOperationalStatus(OperationalStatus.UNDER_MAINTENANCE);
                } else if (request.getTargetStatus() != null) {
                    try {
                        equip.setStatus(EquipmentStatus.valueOf(request.getTargetStatus().trim().toUpperCase()));
                    } catch (Exception ignored) {}
                }
                equipmentRepository.save(equip);
                if (equipmentHistoryRepository != null) {
                    equipmentHistoryRepository.save(new EquipmentHistory(
                            equip, action, prevSt, equip.getStatus(),
                            equip.getLocationName(), equip.getLocationName(),
                            prevCond, equip.getCondition(), staff,
                            notes.isEmpty() ? "QR action " + action : notes
                    ));
                }
                updated = resolveByQrCode(code);
                break;
            }
            case "WASTE_BIN": {
                if (wasteBinRepository != null) {
                    WasteBin bin = wasteBinRepository.findById(initial.getResourceId()).orElse(null);
                    if (bin != null) {
                        if (action.equals("EMPTY_BIN") || action.equals("COMPLETE_CLEANING")) {
                            bin.setCurrentWeightKg(BigDecimal.ZERO);
                            bin.setFillPercentage(0);
                            bin.setStatus("ACTIVE_NORMAL");
                            bin.setLastEmptiedAt(LocalDateTime.now());
                        } else if (action.equals("REPORT_ISSUE") || action.equals("REPORT_FULL")) {
                            bin.setFillPercentage(95);
                            bin.setStatus("CRITICAL_FULL");
                        }
                        wasteBinRepository.save(bin);
                    }
                }
                updated = resolveByQrCode(code);
                break;
            }
            default:
                throw new IllegalArgumentException("Unknown resource type: " + type);
        }

        recordQrScan(updated.getQrCodeIdentifier(), type, updated.getResourceId(), action,
                updated.getStatus(), updated.getLocation(),
                notes.isEmpty() ? "Executed QR workflow action: " + action : notes);
        if (auditService != null) {
            auditService.logAction("QR_ACTION_" + action, type, updated.getQrCodeIdentifier(),
                    "Executed QR action " + action + " on " + updated.getResourceName() + " (Status: " + updated.getStatus() + ")");
        }
        return updated;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getResourceHistory(String qrCode) {
        QrResourceResponse res = resolveByQrCode(qrCode);
        List<Map<String, Object>> history = new ArrayList<>();

        if ("LINEN".equals(res.getResourceType())) {
            for (LinenHistory lh : linenHistoryRepository.findByLinenIdOrderByRecordedAtDesc(res.getResourceId())) {
                history.add(createHistoryEntry(
                        lh.getAction() != null ? lh.getAction() : "STATUS_UPDATE",
                        lh.getNotes() != null ? lh.getNotes() : "Linen status updated to " + lh.getNewStatus(),
                        lh.getPerformedBy() != null ? lh.getPerformedBy() : "Hygiene Staff",
                        lh.getRecordedAt() != null ? lh.getRecordedAt().toString() : LocalDateTime.now().toString(),
                        lh.getNewStatus() != null ? lh.getNewStatus().name() : res.getStatus()));
            }
        } else if ("ROOM".equals(res.getResourceType()) && cleaningLogRepository != null) {
            cleaningLogRepository.findByRoom_RoomId(res.getResourceId()).forEach(cl ->
                    history.add(createHistoryEntry(
                            "CLEANING_" + (cl.getCleaningMethod() != null ? cl.getCleaningMethod().name() : "LOG"),
                            (cl.getDisinfectantUsed() != null ? cl.getDisinfectantUsed() + " — " : "") + (cl.getNotes() != null ? cl.getNotes() : "Room sanitation completed"),
                            cl.getPerformedByStaffName() != null ? cl.getPerformedByStaffName() : "Sanitation Staff",
                            cl.getCompletedAt() != null ? cl.getCompletedAt().toString() : LocalDateTime.now().toString(),
                            cl.getStatus())));
        } else if ("BED".equals(res.getResourceType()) && cleaningLogRepository != null) {
            cleaningLogRepository.findByBed_BedId(res.getResourceId()).forEach(cl ->
                    history.add(createHistoryEntry(
                            "BED_CLEANING",
                            cl.getNotes() != null ? cl.getNotes() : "Bed sanitization performed",
                            cl.getPerformedByStaffName() != null ? cl.getPerformedByStaffName() : "Sanitation Staff",
                            cl.getCompletedAt() != null ? cl.getCompletedAt().toString() : LocalDateTime.now().toString(),
                            cl.getStatus())));
        } else if ("EQUIPMENT".equals(res.getResourceType()) && equipmentHistoryRepository != null) {
            equipmentHistoryRepository.findByEquipment_EquipmentIdOrderByRecordedAtDesc(res.getResourceId()).forEach(eh ->
                    history.add(createHistoryEntry(
                            eh.getAction(),
                            eh.getNotes() != null ? eh.getNotes() : "Equipment updated to " + eh.getNewStatus(),
                            eh.getPerformedBy() != null ? eh.getPerformedBy() : "Biomedical Team",
                            eh.getRecordedAt() != null ? eh.getRecordedAt().toString() : LocalDateTime.now().toString(),
                            eh.getNewStatus() != null ? eh.getNewStatus().name() : res.getStatus())));
        } else if ("WASTE_BIN".equals(res.getResourceType())) {
            wasteLogRepository.findByWasteBin_BinIdOrderByCollectedAtDesc(res.getResourceId()).forEach(wl ->
                    history.add(createHistoryEntry(
                            "WASTE_" + (wl.getWorkflowStatus() != null ? wl.getWorkflowStatus().name() : "COLLECTED"),
                            wl.getWeightKg() + " kg (" + wl.getWasteCategory().name() + ") -> " + wl.getDisposalDestination(),
                            wl.getResponsibleStaffName() != null ? wl.getResponsibleStaffName() : "Waste Ops",
                            wl.getCollectedAt() != null ? wl.getCollectedAt().toString() : LocalDateTime.now().toString(),
                            wl.getHazardStatus().name())));
        }

        if (qrScanLogRepository != null) {
            qrScanLogRepository.findByQrCodeIdentifierOrderByScannedAtDesc(res.getQrCodeIdentifier()).forEach(scan ->
                    history.add(createHistoryEntry(
                            scan.getActionPerformed(),
                            scan.getNotes() != null ? scan.getNotes() : "QR scan recorded",
                            scan.getScannedByName() != null ? scan.getScannedByName() : "Clinical Staff",
                            scan.getScannedAt() != null ? scan.getScannedAt().toString() : LocalDateTime.now().toString(),
                            scan.getStatusAfterScan() != null ? scan.getStatusAfterScan() : res.getStatus())));
        }

        auditLogRepository.findByEntityTypeAndEntityId(res.getResourceType(), res.getQrCodeIdentifier()).forEach(al ->
                history.add(createHistoryEntry(
                        al.getActionType(),
                        al.getDescription(),
                        al.getActorName() != null ? al.getActorName() : "Hospital System",
                        al.getCreatedAt() != null ? al.getCreatedAt().toString() : LocalDateTime.now().toString(),
                        res.getStatus())));

        history.sort((a, b) -> String.valueOf(b.get("timestamp")).compareTo(String.valueOf(a.get("timestamp"))));

        if (history.isEmpty()) {
            history.add(createHistoryEntry(
                    "REGISTERED",
                    res.getResourceName() + " (" + res.getQrCodeIdentifier() + ") active in registry",
                    "Hospital Asset Registry",
                    res.getUpdatedAt() != null ? res.getUpdatedAt().toString() : LocalDateTime.now().toString(),
                    res.getStatus()));
        }

        return history;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getScanHistory(String resourceType) {
        if (qrScanLogRepository == null) return List.of();
        List<QrScanLog> logs = (resourceType != null && !resourceType.isBlank() && !"ALL".equalsIgnoreCase(resourceType))
                ? qrScanLogRepository.findByResourceTypeOrderByScannedAtDesc(resourceType.trim().toUpperCase())
                : qrScanLogRepository.findTop50ByOrderByScannedAtDesc();
        return logs.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("scanId", s.getScanId());
            m.put("qrCodeIdentifier", s.getQrCodeIdentifier());
            m.put("resourceType", s.getResourceType());
            m.put("resourceId", s.getResourceId());
            m.put("actionPerformed", s.getActionPerformed());
            m.put("scannedByName", s.getScannedByName());
            m.put("statusAfterScan", s.getStatusAfterScan());
            m.put("locationContext", s.getLocationContext());
            m.put("notes", s.getNotes());
            m.put("scannedAt", s.getScannedAt());
            return m;
        }).collect(Collectors.toList());
    }

    private void recordQrScan(String code, String type, Long resourceId, String action,
                              String statusAfter, String location, String notes) {
        if (qrScanLogRepository == null) return;
        try {
            QrScanLog log = new QrScanLog();
            log.setQrCodeIdentifier(code);
            log.setResourceType(type);
            log.setResourceId(resourceId);
            log.setActionPerformed(action);
            log.setStatusAfterScan(statusAfter);
            log.setLocationContext(location);
            log.setNotes(notes);
            log.setScannedAt(LocalDateTime.now());
            User user = resolveCurrentUserEntity();
            log.setScannedBy(user);
            log.setScannedByName(user != null ? user.getFullName() : getCurrentStaff());
            qrScanLogRepository.save(log);
        } catch (Exception e) {
            logger.warn("Non-fatal QR scan log save error: {}", e.getMessage());
        }
    }

    private User resolveCurrentUserEntity() {
        if (userRepository == null) return null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !auth.getName().equals("anonymousUser")) {
            return userRepository.findByEmail(auth.getName()).orElse(null);
        }
        return null;
    }

    private Map<String, Object> createHistoryEntry(String actionType, String notes, String staff, String timestamp, String status) {
        Map<String, Object> h = new HashMap<>();
        h.put("actionType", actionType);
        h.put("notes", notes);
        h.put("staff", staff);
        h.put("timestamp", timestamp);
        h.put("status", status);
        return h;
    }
}
