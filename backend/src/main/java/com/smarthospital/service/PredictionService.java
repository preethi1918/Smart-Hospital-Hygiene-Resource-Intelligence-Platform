package com.smarthospital.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import com.smarthospital.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class PredictionService {

    private static final Logger logger = LoggerFactory.getLogger(PredictionService.class);

    @Value("${ml.service.url:http://127.0.0.1:8000}")
    private String mlServiceUrl;

    @Value("${ml.service.timeout-seconds:55}")
    private long mlRequestTimeoutSeconds;

    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final LinenRepository linenRepository;
    private final InventoryRepository inventoryRepository;
    private final InventoryTransactionRepository inventoryTransactionRepository;
    private final EquipmentRepository equipmentRepository;
    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final WasteBinRepository wasteBinRepository;
    private final WasteLogRepository wasteLogRepository;
    private final CleaningLogRepository cleaningLogRepository;
    private final WardHygieneLogRepository wardHygieneLogRepository;
    private final WardHygieneService wardHygieneService;
    private final PredictionRecordRepository predictionRecordRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(45))
            .build();

    public PredictionService(WardRepository wardRepository,
                             RoomRepository roomRepository,
                             BedRepository bedRepository,
                             LinenRepository linenRepository,
                             InventoryRepository inventoryRepository,
                             InventoryTransactionRepository inventoryTransactionRepository,
                             EquipmentRepository equipmentRepository,
                             MaintenanceRequestRepository maintenanceRequestRepository,
                             WasteBinRepository wasteBinRepository,
                             WasteLogRepository wasteLogRepository,
                             CleaningLogRepository cleaningLogRepository,
                             WardHygieneLogRepository wardHygieneLogRepository,
                             WardHygieneService wardHygieneService,
                             PredictionRecordRepository predictionRecordRepository,
                             UserRepository userRepository,
                             AuditService auditService,
                             ObjectMapper objectMapper) {
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.linenRepository = linenRepository;
        this.inventoryRepository = inventoryRepository;
        this.inventoryTransactionRepository = inventoryTransactionRepository;
        this.equipmentRepository = equipmentRepository;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.wasteBinRepository = wasteBinRepository;
        this.wasteLogRepository = wasteLogRepository;
        this.cleaningLogRepository = cleaningLogRepository;
        this.wardHygieneLogRepository = wardHygieneLogRepository;
        this.wardHygieneService = wardHygieneService;
        this.predictionRecordRepository = predictionRecordRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public Map<String, Object> generateComprehensivePredictions() {
        Map<String, Object> payload = buildOperationalPayload();
        try {
            String requestBody = objectMapper.writeValueAsString(payload);
            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(URI.create(mlBaseUrl() + "/predict/comprehensive"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(mlRequestTimeoutSeconds))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                Map<String, Object> mlResult = objectMapper.readValue(response.body(), new TypeReference<>() {});
                int persistedCount = persistPredictions(mlResult, payload);
                mlResult.put("persistedRecordsCount", persistedCount);
                mlResult.put("mlServiceOnline", true);
                auditService.logAction("ML_PREDICTIONS_GENERATED", "ML_PREDICTION", "COMPREHENSIVE",
                        "Generated and persisted " + persistedCount + " Scikit-learn predictive intelligence results");
                return mlResult;
            }
            logger.warn("ML service responded HTTP {}", response.statusCode());
        } catch (Exception ex) {
            logger.warn("Python FastAPI ML service unreachable at {}: {}", mlServiceUrl, ex.getMessage());
        }

        // Graceful degradation when ML microservice is offline - never fabricate ML scores
        Map<String, Object> fallback = new LinkedHashMap<>();
        fallback.put("generatedAt", LocalDateTime.now().toString());
        fallback.put("mlServiceStatus", "OFFLINE");
        fallback.put("mlServiceOnline", false);
        fallback.put("insufficientData", true);
        fallback.put("sufficiencyWarnings", List.of(
                "Predictive ML Engine is currently warming up or unreachable. Stored historical predictions remain available."
        ));
        fallback.put("storedHistory", getStoredPredictions(null));
        fallback.put("modelMetricsSummary", getCachedMetricsFromDisk());
        return fallback;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getStoredPredictions(String predictionType) {
        List<PredictionRecord> records = (predictionType != null && !predictionType.isBlank() && !"ALL".equalsIgnoreCase(predictionType))
                ? predictionRecordRepository.findByPredictionTypeOrderByGeneratedAtDesc(predictionType.trim().toUpperCase())
                : predictionRecordRepository.findTop50ByOrderByGeneratedAtDesc();

        return records.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("predictionId", r.getPredictionId());
            m.put("predictionType", r.getPredictionType());
            m.put("targetScope", r.getTargetScope());
            m.put("targetId", r.getTargetId());
            m.put("modelName", r.getModelName());
            m.put("modelVersion", r.getModelVersion());
            m.put("confidenceScore", r.getConfidenceScore());
            m.put("predictedValue", r.getPredictedValue());
            m.put("predictedLabel", r.getPredictedLabel());
            m.put("explanation", r.getExplanation());
            m.put("recommendation", r.getRecommendation());
            m.put("insufficientData", r.getInsufficientData());
            m.put("generatedAt", r.getGeneratedAt());
            return m;
        }).collect(Collectors.toList());
    }

    public Map<String, Object> getModelMetrics() {
        try {
            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(URI.create(mlBaseUrl() + "/metrics"))
                    .timeout(Duration.ofSeconds(mlRequestTimeoutSeconds))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                Map<String, Object> metrics = objectMapper.readValue(response.body(), new TypeReference<>() {});
                metrics.put("mlServiceOnline", true);
                return metrics;
            }
        } catch (Exception ignored) {}
        Map<String, Object> disk = getCachedMetricsFromDisk();
        disk.put("mlServiceOnline", false);
        return disk;
    }

    @Transactional
    public Map<String, Object> triggerRetrain() {
        try {
            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(URI.create(mlBaseUrl() + "/retrain"))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(mlRequestTimeoutSeconds))
                    .POST(HttpRequest.BodyPublishers.ofString("{}"))
                    .build();
            HttpResponse<String> response = httpClient.send(httpReq, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                Map<String, Object> res = objectMapper.readValue(response.body(), new TypeReference<>() {});
                auditService.logAction("ML_MODELS_RETRAINED", "ML_ENGINE", "SCIKIT_LEARN",
                        "Triggered Scikit-learn model retraining and evaluation");
                return res;
            }
        } catch (Exception ex) {
            logger.warn("Unable to retrain ML service: {}", ex.getMessage());
        }
        return Map.of("status", "OFFLINE", "message", "Predictive ML Engine is currently unreachable or warming up");
    }

    private Map<String, Object> buildOperationalPayload() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now();
        List<Room> allRooms = roomRepository.findAll();

        List<Map<String, Object>> wardFeatures = new ArrayList<>();
        for (Map<String, Object> wm : wardHygieneService.computeAllWardHygiene()) {
            Integer wardId = (Integer) wm.get("wardId");
            long occRooms = allRooms.stream()
                    .filter(r -> r.getWard() != null && r.getWard().getWardId().equals(wardId)
                            && r.getReadinessStatus() == ReadinessStatus.OCCUPIED)
                    .count();
            int maxFill = wasteBinRepository.findByWard_WardId(wardId).stream()
                    .mapToInt(b -> b.getFillPercentage() != null ? b.getFillPercentage() : 0)
                    .max().orElse(35);

            List<WardHygieneLog> hist = wardHygieneLogRepository.findByWard_WardIdOrderByRecordedAtDesc(wardId);
            double delta7d = 0.0;
            if (hist.size() >= 2) {
                double latest = hist.get(0).getHygieneScore().doubleValue();
                double oldest = hist.get(hist.size() - 1).getHygieneScore().doubleValue();
                delta7d = Math.round((latest - oldest) * 100.0) / 100.0;
            }

            Map<String, Object> wf = new LinkedHashMap<>(wm);
            wf.put("occupiedRoomsCount", occRooms);
            wf.put("maxWasteFillPct", maxFill);
            wf.put("scoreDelta7d", delta7d);
            wf.put("avgTurnaroundMin", 30.0);
            wardFeatures.add(wf);
        }

        List<Linen> linen = linenRepository.findAll();
        List<Bed> beds = bedRepository.findAll();
        Map<String, Object> linenSummary = new LinkedHashMap<>();
        linenSummary.put("totalLinen", linen.size());
        linenSummary.put("cleanCount", linen.stream().filter(l -> l.getStatus() == LinenStatus.CLEAN).count());
        linenSummary.put("inLaundryCount", linen.stream().filter(l -> l.getStatus() == LinenStatus.IN_LAUNDRY).count());
        linenSummary.put("dueForChangeCount", linen.stream().filter(l -> l.getStatus() == LinenStatus.DUE_FOR_CHANGE).count());
        linenSummary.put("avgWashCycles", linen.stream().mapToInt(l -> l.getWashCycleCount() != null ? l.getWashCycleCount() : 0).average().orElse(10.0));
        linenSummary.put("totalBeds", beds.size());
        linenSummary.put("occupiedBeds", beds.stream().filter(b -> b.getOperationalStatus() == OperationalStatus.OCCUPIED).count());
        long critWards = wardRepository.findAll().stream()
                .filter(w -> w.getWardType() == WardType.ICU || w.getWardType() == WardType.NICU || w.getWardType() == WardType.OPERATION_THEATRE)
                .count();
        linenSummary.put("criticalWardRatio", wardFeatures.isEmpty() ? 0.5 : Math.min(1.0, (double) critWards / wardFeatures.size()));

        List<Map<String, Object>> invFeatures = new ArrayList<>();
        for (Inventory item : inventoryRepository.findAll()) {
            List<InventoryTransaction> txs = inventoryTransactionRepository.findByInventory_ItemIdOrderByTransactionAtDesc(item.getItemId());
            int outSum = txs.stream()
                    .filter(t -> t.getQuantityChange() < 0 && t.getTransactionAt() != null && t.getTransactionAt().isAfter(now.minusDays(14)))
                    .mapToInt(t -> Math.abs(t.getQuantityChange()))
                    .sum();
            double dailyUsage = outSum > 0 ? Math.max(2.0, outSum / 14.0) : Math.max(2.0, item.getMinimumThreshold() * 0.14);
            long daysSinceRestock = item.getLastRestockedAt() != null ? Math.max(0, ChronoUnit.DAYS.between(item.getLastRestockedAt(), now)) : 7;

            Map<String, Object> im = new LinkedHashMap<>();
            im.put("itemId", item.getItemId());
            im.put("itemCode", item.getItemCode());
            im.put("itemName", item.getItemName());
            im.put("currentStock", item.getCurrentStock());
            im.put("minimumThreshold", item.getMinimumThreshold());
            im.put("reorderQuantity", item.getReorderQuantity());
            im.put("dailyConsumptionAvg", dailyUsage);
            im.put("daysSinceRestock", daysSinceRestock);
            invFeatures.add(im);
        }

        List<Map<String, Object>> equipFeatures = new ArrayList<>();
        for (Equipment eq : equipmentRepository.findAll()) {
            List<MaintenanceRequest> reqs = maintenanceRequestRepository.findByEquipment_EquipmentIdOrderByCreatedAtDesc(eq.getEquipmentId());
            long totalDowntime = reqs.stream().mapToLong(r -> r.getDowntimeMinutes() != null ? r.getDowntimeMinutes() : 0L).sum();
            long daysSinceLast = eq.getLastMaintenanceDate() != null ? Math.max(1, ChronoUnit.DAYS.between(eq.getLastMaintenanceDate(), today)) : 90;
            long daysUntilDue = eq.getNextMaintenanceDue() != null ? ChronoUnit.DAYS.between(today, eq.getNextMaintenanceDue()) : 45;

            Map<String, Object> em = new LinkedHashMap<>();
            em.put("equipmentId", eq.getEquipmentId());
            em.put("equipmentCode", eq.getEquipmentCode());
            em.put("name", eq.getName());
            em.put("category", eq.getCategory().name());
            em.put("condition", eq.getCondition() != null ? eq.getCondition().name() : "GOOD");
            em.put("daysSinceLastMaintenance", daysSinceLast);
            em.put("daysUntilNextDue", daysUntilDue);
            em.put("pastMaintenanceCount", reqs.size());
            em.put("totalDowntimeMinutes", totalDowntime);
            equipFeatures.add(em);
        }

        double occRatio = allRooms.isEmpty() ? 0.5 : (double) allRooms.stream().filter(r -> r.getReadinessStatus() == ReadinessStatus.OCCUPIED).count() / allRooms.size();
        double dailyWaste = wasteLogRepository.findAll().stream()
                .filter(w -> w.getCollectedAt() != null && w.getCollectedAt().isAfter(now.minusDays(7)))
                .mapToDouble(w -> w.getWeightKg() != null ? w.getWeightKg().doubleValue() : 0.0).sum() / 7.0;

        Map<String, Object> telemetry = new LinkedHashMap<>();
        telemetry.put("occupancyRatio", Math.max(0.25, occRatio));
        telemetry.put("dailyLinenChanges", Math.max(4.0, (double) linen.size() * 0.45));
        telemetry.put("dailyChemicalLiters", Math.max(3.0, occRatio * 15.0));
        telemetry.put("dailyWasteKg", Math.max(6.0, dailyWaste));

        long historyCount = wardHygieneLogRepository.count() + cleaningLogRepository.count();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("wards", wardFeatures);
        payload.put("linen_summary", linenSummary);
        payload.put("inventory_items", invFeatures);
        payload.put("equipment_items", equipFeatures);
        payload.put("consumption_telemetry", telemetry);
        payload.put("history_points_count", historyCount);
        return payload;
    }

    @SuppressWarnings("unchecked")
    private int persistPredictions(Map<String, Object> mlResult, Map<String, Object> payload) {
        User cur = resolveCurrentUser();
        String version = String.valueOf(mlResult.getOrDefault("modelVersion", "1.0.0"));
        int savedCount = 0;

        if (mlResult.get("cleaningWorkloadForecasts") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    PredictionRecord r = new PredictionRecord();
                    r.setPredictionType("CLEANING_WORKLOAD");
                    r.setTargetScope(String.valueOf(m.get("wardName")));
                    r.setTargetId(m.get("wardId") != null ? Long.valueOf(m.get("wardId").toString()) : null);
                    r.setModelName("GradientBoostingRegressor");
                    r.setModelVersion(version);
                    r.setPredictedValue(toBigDecimal(m.get("predictedTasksNext24h")));
                    r.setPredictedLabel(m.get("predictedTasksNext24h") + " tasks/24h");
                    r.setConfidenceScore(toBigDecimal(m.get("confidence")));
                    r.setExplanation(String.valueOf(m.get("explanation")));
                    r.setGeneratedBy(cur);
                    r.setInsufficientData(false);
                    predictionRecordRepository.save(r);
                    savedCount++;
                }
            }
        }

        if (mlResult.get("wardHygieneDeteriorationRisks") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    PredictionRecord r = new PredictionRecord();
                    r.setPredictionType("HYGIENE_DETERIORATION");
                    r.setTargetScope(String.valueOf(m.get("wardName")));
                    r.setTargetId(m.get("wardId") != null ? Long.valueOf(m.get("wardId").toString()) : null);
                    r.setModelName("RandomForestClassifier");
                    r.setModelVersion(version);
                    r.setPredictedValue(toBigDecimal(m.get("deteriorationProbability")));
                    r.setPredictedLabel(String.valueOf(m.get("riskLabel")));
                    r.setConfidenceScore(toBigDecimal(m.get("confidence")));
                    r.setExplanation(String.valueOf(m.get("explanation")));
                    r.setInsufficientData(Boolean.TRUE.equals(m.get("insufficientData")));
                    r.setGeneratedBy(cur);
                    predictionRecordRepository.save(r);
                    savedCount++;
                }
            }
        }

        if (mlResult.get("linenDemandForecast") instanceof Map<?, ?> lm) {
            PredictionRecord r = new PredictionRecord();
            r.setPredictionType("LINEN_DEMAND");
            r.setTargetScope("HOSPITAL_LINEN_POOL");
            r.setModelName("RandomForestRegressor");
            r.setModelVersion(version);
            r.setPredictedValue(toBigDecimal(lm.get("predictedDemand48h")));
            r.setPredictedLabel(lm.get("predictedDemand48h") + " sets/48h");
            r.setConfidenceScore(toBigDecimal(lm.get("confidence")));
            r.setExplanation(String.valueOf(lm.get("explanation")));
            r.setInsufficientData(Boolean.TRUE.equals(lm.get("insufficientData")));
            r.setGeneratedBy(cur);
            predictionRecordRepository.save(r);
            savedCount++;
        }

        if (mlResult.get("equipmentMaintenanceRisks") instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> m) {
                    PredictionRecord r = new PredictionRecord();
                    r.setPredictionType("EQUIPMENT_MAINTENANCE_RISK");
                    r.setTargetScope(String.valueOf(m.get("equipmentCode")));
                    r.setTargetId(m.get("equipmentId") != null ? Long.valueOf(m.get("equipmentId").toString()) : null);
                    r.setModelName("RandomForestClassifier");
                    r.setModelVersion(version);
                    r.setPredictedValue(toBigDecimal(m.get("failureRiskProbability")));
                    r.setPredictedLabel(String.valueOf(m.get("riskTier")));
                    r.setConfidenceScore(toBigDecimal(m.get("confidence")));
                    r.setExplanation(String.valueOf(m.get("explanation")));
                    r.setGeneratedBy(cur);
                    predictionRecordRepository.save(r);
                    savedCount++;
                }
            }
        }
        return savedCount;
    }

    private Map<String, Object> getCachedMetricsFromDisk() {
        List<String> candidatePaths = List.of(
                "ml/models/model_metrics.json",
                "../ml/models/model_metrics.json"
        );
        for (String path : candidatePaths) {
            File file = new File(path);
            if (file.exists()) {
                try {
                    return objectMapper.readValue(file, new TypeReference<>() {});
                } catch (Exception ignored) {}
            }
        }
        return new LinkedHashMap<>(Map.of("models", Map.of(), "message", "No trained metrics file found locally"));
    }

    private String mlBaseUrl() {
        return mlServiceUrl == null ? "http://127.0.0.1:8000" : mlServiceUrl.trim().replaceAll("/+$", "");
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val == null) return null;
        try {
            return new BigDecimal(val.toString());
        } catch (Exception e) {
            return null;
        }
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }
}
