package com.smarthospital.service;

import com.smarthospital.dto.WasteDtos;
import com.smarthospital.exception.DuplicateResourceException;
import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.HazardStatus;
import com.smarthospital.model.enums.WasteCategory;
import com.smarthospital.model.enums.WasteWorkflowStatus;
import com.smarthospital.repository.*;
import com.smarthospital.security.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class WasteService {

    private final WasteCategoryConfigRepository categoryConfigRepository;
    private final WasteBinRepository wasteBinRepository;
    private final WasteLogRepository wasteLogRepository;
    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public WasteService(WasteCategoryConfigRepository categoryConfigRepository,
                        WasteBinRepository wasteBinRepository,
                        WasteLogRepository wasteLogRepository,
                        WardRepository wardRepository,
                        RoomRepository roomRepository,
                        UserRepository userRepository,
                        AuditService auditService) {
        this.categoryConfigRepository = categoryConfigRepository;
        this.wasteBinRepository = wasteBinRepository;
        this.wasteLogRepository = wasteLogRepository;
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    // --- Waste Category Compliance Configurations ---

    @Transactional(readOnly = true)
    public List<WasteCategoryConfig> listCategories() {
        return categoryConfigRepository.findAll();
    }

    @Transactional
    public WasteCategoryConfig saveCategory(Long id, WasteDtos.CategoryConfigRequest req) {
        WasteCategoryConfig cfg;
        if (id != null) {
            cfg = categoryConfigRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Waste category config not found: " + id));
        } else {
            String code = req.getCategoryCode().trim().toUpperCase().replace(" ", "_");
            if (categoryConfigRepository.findByCategoryCode(code).isPresent()) {
                throw new DuplicateResourceException("Waste category code already exists: " + code);
            }
            cfg = new WasteCategoryConfig();
            cfg.setCategoryCode(code);
        }
        cfg.setDisplayName(req.getDisplayName().trim());
        cfg.setBagColor(req.getBagColor().trim());
        cfg.setColorHex(req.getColorHex() != null ? req.getColorHex() : "#f59e0b");
        cfg.setComplianceStandard(req.getComplianceStandard() != null ? req.getComplianceStandard() : "BMW Management Rules 2016");
        cfg.setMaxRetentionHours(req.getMaxRetentionHours() != null ? req.getMaxRetentionHours() : 24);
        cfg.setDisposalMethod(req.getDisposalMethod().trim());
        cfg.setSegregationInstructions(req.getSegregationInstructions());
        cfg.setActive(req.getActive() != null ? req.getActive() : Boolean.TRUE);
        WasteCategoryConfig saved = categoryConfigRepository.save(cfg);

        auditService.logAction("WASTE_CATEGORY_CONFIGURED", "WASTE_CATEGORY", saved.getCategoryCode(),
                "Saved biomedical waste category compliance rule: " + saved.getDisplayName());
        return saved;
    }

    // --- Persistent QR Waste Bins ---

    @Transactional(readOnly = true)
    public List<WasteDtos.BinResponse> listBins(Integer wardId, WasteCategory category) {
        return wasteBinRepository.findAllByOrderByBinIdAsc().stream()
                .filter(b -> wardId == null || (b.getWard() != null && b.getWard().getWardId().equals(wardId)))
                .filter(b -> category == null || b.getWasteCategory() == category)
                .map(this::toBinResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public WasteDtos.BinResponse createOrUpdateBin(Long id, WasteDtos.BinRequest req) {
        WasteBin bin;
        if (id != null) {
            bin = wasteBinRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Waste bin not found: " + id));
        } else {
            if (wasteBinRepository.findByBinCode(req.getBinCode().trim()).isPresent()) {
                throw new DuplicateResourceException("Bin code already exists: " + req.getBinCode());
            }
            bin = new WasteBin();
            bin.setBinCode(req.getBinCode().trim());
            bin.setQrCodeIdentifier(req.getQrCodeIdentifier() != null && !req.getQrCodeIdentifier().isBlank()
                    ? req.getQrCodeIdentifier().trim()
                    : "QR-" + req.getBinCode().trim().toUpperCase());
        }
        bin.setBinName(req.getBinName().trim());
        bin.setWasteCategory(req.getWasteCategory());
        bin.setCapacityKg(req.getCapacityKg() != null ? req.getCapacityKg() : new BigDecimal("25.00"));
        bin.setCurrentWeightKg(req.getCurrentWeightKg() != null ? req.getCurrentWeightKg() : BigDecimal.ZERO);
        if (req.getWardId() != null) {
            bin.setWard(wardRepository.findById(req.getWardId())
                    .orElseThrow(() -> new ResourceNotFoundException("Ward not found: " + req.getWardId())));
        }
        if (req.getRoomId() != null) {
            Room room = roomRepository.findById(req.getRoomId())
                    .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + req.getRoomId()));
            bin.setRoom(room);
            if (bin.getWard() == null) bin.setWard(room.getWard());
        }
        bin.setLocationName(req.getLocationName() != null ? req.getLocationName()
                : (bin.getWard() != null ? bin.getWard().getName() : "Hospital Facility"));
        recalcBinFill(bin);
        WasteBin saved = wasteBinRepository.save(bin);

        auditService.logAction("WASTE_BIN_SAVED", "WASTE_BIN", saved.getBinCode(),
                "Registered/updated biomedical waste bin " + saved.getBinCode() + " (" + saved.getWasteCategory() + ")");
        return toBinResponse(saved);
    }

    // --- Waste Generation, Collection, Segregation, Disposal Logs ---

    @Transactional(readOnly = true)
    public List<WasteDtos.WasteLogResponse> listWasteLogs(Integer wardId, WasteCategory category, WasteWorkflowStatus status) {
        return wasteLogRepository.findAllByOrderByCollectedAtDesc().stream()
                .filter(w -> wardId == null || (w.getWard() != null && w.getWard().getWardId().equals(wardId)))
                .filter(w -> category == null || w.getWasteCategory() == category)
                .filter(w -> status == null || w.getWorkflowStatus() == status)
                .map(this::toLogResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public WasteDtos.WasteLogResponse createWasteLog(WasteDtos.WasteLogRequest req) {
        Ward ward = wardRepository.findById(req.getWardId())
                .orElseThrow(() -> new ResourceNotFoundException("Ward not found: " + req.getWardId()));

        WasteLog log = new WasteLog();
        log.setWard(ward);
        if (req.getRoomId() != null) {
            log.setRoom(roomRepository.findById(req.getRoomId())
                    .orElseThrow(() -> new ResourceNotFoundException("Room not found: " + req.getRoomId())));
        }

        WasteBin bin = null;
        if (req.getWasteBinId() != null) {
            bin = wasteBinRepository.findById(req.getWasteBinId())
                    .orElseThrow(() -> new ResourceNotFoundException("Waste bin not found: " + req.getWasteBinId()));
            log.setWasteBin(bin);
            BigDecimal updatedWt = (bin.getCurrentWeightKg() != null ? bin.getCurrentWeightKg() : BigDecimal.ZERO).add(req.getWeightKg());
            bin.setCurrentWeightKg(updatedWt);
            recalcBinFill(bin);
            wasteBinRepository.save(bin);
        }

        User actor = resolveCurrentUser();
        log.setCollectedBy(actor);
        log.setResponsibleStaffName(req.getResponsibleStaffName() != null && !req.getResponsibleStaffName().isBlank()
                ? req.getResponsibleStaffName().trim()
                : (actor != null ? actor.getFullName() : "Hospital Waste Ops"));
        log.setWasteCategory(req.getWasteCategory());
        log.setManifestNumber("MF-BMW-" + (System.currentTimeMillis() % 1000000));
        log.setContainerBarcodeOrRfid(req.getContainerBarcodeOrRfid() != null && !req.getContainerBarcodeOrRfid().isBlank()
                ? req.getContainerBarcodeOrRfid().trim()
                : "TAG-" + req.getWasteCategory().name().substring(0, 3) + "-" + (System.currentTimeMillis() % 10000));
        log.setWeightKg(req.getWeightKg());
        log.setFillPercentage(bin != null ? bin.getFillPercentage() : (req.getFillPercentage() != null ? req.getFillPercentage() : 65));
        log.setDisposalDestination(req.getDisposalDestination() != null && !req.getDisposalDestination().isBlank()
                ? req.getDisposalDestination().trim()
                : defaultDestinationFor(req.getWasteCategory()));
        log.setHazardStatus(req.getHazardStatus() != null ? req.getHazardStatus() : HazardStatus.CONTAINED_SEALED);
        log.setWorkflowStatus(req.getWorkflowStatus() != null ? req.getWorkflowStatus() : WasteWorkflowStatus.GENERATED);
        log.setSegregationVerified(req.getSegregationVerified() != null ? req.getSegregationVerified() : Boolean.TRUE);
        log.setCollectedAt(LocalDateTime.now());
        if (log.getWorkflowStatus() == WasteWorkflowStatus.DISPOSED) {
            log.setDisposedAt(LocalDateTime.now());
        }
        log.setNotes(req.getNotes());

        WasteLog saved = wasteLogRepository.save(log);
        auditService.logStateChange("WASTE_RECORD_CREATED", "WASTE_LOG", saved.getManifestNumber(),
                null, Map.of("category", saved.getWasteCategory().name(), "weightKg", saved.getWeightKg(),
                        "status", saved.getWorkflowStatus().name()),
                "Recorded " + saved.getWeightKg() + " kg of " + saved.getWasteCategory().name() + " waste in " + ward.getName());
        return toLogResponse(saved);
    }

    @Transactional
    public WasteDtos.WasteLogResponse advanceWorkflow(Long id, WasteWorkflowStatus targetStatus, WasteDtos.DisposeRequest body) {
        WasteLog log = wasteLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Waste record not found: " + id));
        String prev = log.getWorkflowStatus() != null ? log.getWorkflowStatus().name() : "UNKNOWN";
        log.setWorkflowStatus(targetStatus);

        if (targetStatus == WasteWorkflowStatus.SEGREGATED) {
            log.setSegregationVerified(Boolean.TRUE);
        } else if (targetStatus == WasteWorkflowStatus.COLLECTED) {
            log.setCollectedAt(LocalDateTime.now());
            User cur = resolveCurrentUser();
            if (cur != null) {
                log.setCollectedBy(cur);
                log.setResponsibleStaffName(cur.getFullName());
            }
        } else if (targetStatus == WasteWorkflowStatus.DISPOSED || targetStatus == WasteWorkflowStatus.AUDITED) {
            if (log.getDisposedAt() == null) {
                log.setDisposedAt(LocalDateTime.now());
            }
            if (body != null && body.getDisposalDestination() != null && !body.getDisposalDestination().isBlank()) {
                log.setDisposalDestination(body.getDisposalDestination().trim());
            }
            log.setHazardStatus(body != null && body.getHazardStatus() != null
                    ? body.getHazardStatus() : HazardStatus.TRANSFER_COMPLETED);
            if (log.getWasteBin() != null) {
                WasteBin bin = log.getWasteBin();
                bin.setCurrentWeightKg(BigDecimal.ZERO);
                bin.setFillPercentage(0);
                bin.setStatus("ACTIVE_NORMAL");
                bin.setLastEmptiedAt(LocalDateTime.now());
                wasteBinRepository.save(bin);
            }
        }
        if (body != null && body.getNotes() != null && !body.getNotes().isBlank()) {
            log.setNotes(body.getNotes());
        }
        WasteLog saved = wasteLogRepository.save(log);
        auditService.logStateChange("WASTE_WORKFLOW_" + targetStatus.name(), "WASTE_LOG", saved.getManifestNumber(),
                Map.of("workflowStatus", prev), Map.of("workflowStatus", targetStatus.name()),
                "Updated biomedical waste manifest " + saved.getManifestNumber() + " to " + targetStatus.name());
        return toLogResponse(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWasteStats() {
        List<WasteLog> logs = wasteLogRepository.findAll();
        List<WasteBin> bins = wasteBinRepository.findAll();
        BigDecimal totalWeightKg = logs.stream()
                .map(WasteLog::getWeightKg)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, BigDecimal> weightByCategory = new LinkedHashMap<>();
        for (WasteCategory cat : WasteCategory.values()) {
            BigDecimal sum = logs.stream()
                    .filter(l -> l.getWasteCategory() == cat && l.getWeightKg() != null)
                    .map(WasteLog::getWeightKg)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            weightByCategory.put(cat.name(), sum);
        }

        long binsNeedingCollection = bins.stream().filter(b -> b.getFillPercentage() >= 80).count();
        long unverifiedSegregation = logs.stream().filter(l -> Boolean.FALSE.equals(l.getSegregationVerified())).count();
        long disposedCount = logs.stream().filter(l -> l.getWorkflowStatus() == WasteWorkflowStatus.DISPOSED
                || l.getWorkflowStatus() == WasteWorkflowStatus.AUDITED).count();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalLogs", logs.size());
        stats.put("totalWeightKg", totalWeightKg);
        stats.put("weightByCategory", weightByCategory);
        stats.put("totalBins", bins.size());
        stats.put("binsNeedingCollection", binsNeedingCollection);
        stats.put("disposedManifests", disposedCount);
        stats.put("segregationComplianceRate", logs.isEmpty() ? 100.0
                : Math.round(((logs.size() - unverifiedSegregation) * 1000.0 / logs.size())) / 10.0);
        return stats;
    }

    private void recalcBinFill(WasteBin bin) {
        if (bin.getCapacityKg() != null && bin.getCapacityKg().compareTo(BigDecimal.ZERO) > 0) {
            int pct = bin.getCurrentWeightKg()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(bin.getCapacityKg(), 0, RoundingMode.HALF_UP)
                    .intValue();
            int clamped = Math.max(0, Math.min(100, pct));
            bin.setFillPercentage(clamped);
            if (clamped >= 90) bin.setStatus("CRITICAL_FULL");
            else if (clamped >= 80) bin.setStatus("NEEDS_COLLECTION");
            else bin.setStatus("ACTIVE_NORMAL");
        }
    }

    private String defaultDestinationFor(WasteCategory cat) {
        return switch (cat) {
            case YELLOW_INFECTIOUS -> "Authorized CBWTF Incineration Plant";
            case RED_SHARPS_PLASTICS -> "Hospital Central Autoclave + Shredder";
            case BLUE_GLASSWARE_METALLIC -> "Hydroclave Disinfection & Certified Recycler";
            case PURPLE_CYTOTOXIC -> "Licensed High-Temp Chemical Incinerator";
            case BLACK_GENERAL_NONHAZARDOUS -> "Municipal Sanitary Disposal";
        };
    }

    private WasteDtos.BinResponse toBinResponse(WasteBin bin) {
        WasteDtos.BinResponse dto = new WasteDtos.BinResponse();
        dto.setBinId(bin.getBinId());
        dto.setBinCode(bin.getBinCode());
        dto.setBinName(bin.getBinName());
        dto.setQrCodeIdentifier(bin.getQrCodeIdentifier());
        dto.setWasteCategory(bin.getWasteCategory());
        if (bin.getWard() != null) {
            dto.setWardId(bin.getWard().getWardId());
            dto.setWardName(bin.getWard().getName());
        }
        if (bin.getRoom() != null) {
            dto.setRoomId(bin.getRoom().getRoomId());
            dto.setRoomNumber(bin.getRoom().getRoomNumber());
        }
        dto.setLocationName(bin.getLocationName());
        dto.setCapacityKg(bin.getCapacityKg());
        dto.setCurrentWeightKg(bin.getCurrentWeightKg());
        dto.setFillPercentage(bin.getFillPercentage());
        dto.setStatus(bin.getStatus());
        dto.setLastEmptiedAt(bin.getLastEmptiedAt());
        return dto;
    }

    private WasteDtos.WasteLogResponse toLogResponse(WasteLog log) {
        WasteDtos.WasteLogResponse dto = new WasteDtos.WasteLogResponse();
        dto.setWasteLogId(log.getWasteLogId());
        dto.setManifestNumber(log.getManifestNumber());
        if (log.getWard() != null) {
            dto.setWardId(log.getWard().getWardId());
            dto.setWardName(log.getWard().getName());
        }
        if (log.getRoom() != null) {
            dto.setRoomId(log.getRoom().getRoomId());
            dto.setRoomNumber(log.getRoom().getRoomNumber());
        }
        if (log.getWasteBin() != null) {
            dto.setWasteBinId(log.getWasteBin().getBinId());
            dto.setWasteBinCode(log.getWasteBin().getBinCode());
        }
        dto.setWasteCategory(log.getWasteCategory());
        dto.setContainerBarcodeOrRfid(log.getContainerBarcodeOrRfid());
        dto.setWeightKg(log.getWeightKg());
        dto.setFillPercentage(log.getFillPercentage());
        dto.setDisposalDestination(log.getDisposalDestination());
        dto.setHazardStatus(log.getHazardStatus());
        dto.setWorkflowStatus(log.getWorkflowStatus());
        dto.setSegregationVerified(log.getSegregationVerified());
        dto.setResponsibleStaffName(log.getResponsibleStaffName());
        dto.setCollectedAt(log.getCollectedAt());
        dto.setDisposedAt(log.getDisposedAt());
        dto.setNotes(log.getNotes());
        return dto;
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }
}
