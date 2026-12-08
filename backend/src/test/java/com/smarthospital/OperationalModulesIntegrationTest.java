package com.smarthospital;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthospital.dto.InventoryDtos;
import com.smarthospital.dto.LoginRequest;
import com.smarthospital.dto.MaintenanceDtos;
import com.smarthospital.dto.WasteDtos;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.EquipmentRepository;
import com.smarthospital.repository.WardRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class OperationalModulesIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EquipmentRepository equipmentRepository;
    @Autowired private WardRepository wardRepository;

    private String adminToken;
    private String cleanerToken;

    @BeforeEach
    void setupTokens() throws Exception {
        adminToken = loginAndGetToken("admin@hospital.com", "Admin@123456");
        cleanerToken = loginAndGetToken("cleaner@hospital.com", "Cleaner@123456");
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("token").asText();
    }

    @Test
    @DisplayName("Module 6: Maintenance fault -> assign -> start -> complete updates equipment & downtime")
    void maintenanceWorkflowEndToEnd() throws Exception {
        Long equipId = equipmentRepository.findAll().get(0).getEquipmentId();

        MaintenanceDtos.CreateRequest fault = new MaintenanceDtos.CreateRequest();
        fault.setEquipmentId(equipId);
        fault.setTitle("Test Oxygen Valve Pressure Fluctuation");
        fault.setProblemDescription("Automated JUnit fault verification");
        fault.setPriority(MaintenancePriority.HIGH);
        fault.setFaultReport(true);

        MvcResult createRes = mockMvc.perform(post("/api/maintenance/fault")
                        .header("Authorization", "Bearer " + cleanerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fault)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("REQUESTED"))
                .andReturn();

        Long requestId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("requestId").asLong();

        MaintenanceDtos.AssignRequest assign = new MaintenanceDtos.AssignRequest();
        assign.setAssignedTechnicianName("Ananya Menon");
        assign.setScheduledDate(LocalDate.now());

        mockMvc.perform(patch("/api/maintenance/" + requestId + "/assign")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(assign)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));

        mockMvc.perform(patch("/api/maintenance/" + requestId + "/start")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        MaintenanceDtos.CompleteRequest complete = new MaintenanceDtos.CompleteRequest();
        complete.setPartsReplaced("Seal O-ring kit");
        complete.setCost(new BigDecimal("125.50"));
        complete.setDowntimeMinutes(45L);
        complete.setResolutionNotes("Calibrated and pressure-tested");

        mockMvc.perform(patch("/api/maintenance/" + requestId + "/complete")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(complete)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.downtimeMinutes").value(45));

        mockMvc.perform(get("/api/maintenance/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDowntimeMinutes", greaterThanOrEqualTo(45)));
    }

    @Test
    @DisplayName("Module 7: Inventory stock-in, stock-out threshold transitions, insufficient stock rejection, expiry check")
    void inventoryWorkflowEndToEnd() throws Exception {
        InventoryDtos.ItemRequest req = new InventoryDtos.ItemRequest();
        req.setItemCode("INV-TEST-DIS-" + System.currentTimeMillis() % 10000);
        req.setItemName("Test Quat Wipes Tub");
        req.setCategory(InventoryCategory.SURFACE_DISINFECTANT);
        req.setCurrentStock(20);
        req.setUnitOfMeasure("Tubs");
        req.setMinimumThreshold(10);
        req.setReorderQuantity(50);
        req.setExpiryDate(LocalDate.now().plusDays(12));
        req.setSupplierName("TestMed Corp");

        MvcResult created = mockMvc.perform(post("/api/inventory")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ADEQUATE"))
                .andReturn();

        Long itemId = objectMapper.readTree(created.getResponse().getContentAsString())
                .path("data").path("itemId").asLong();

        InventoryDtos.StockMovementRequest out = new InventoryDtos.StockMovementRequest();
        out.setQuantity(12);
        mockMvc.perform(post("/api/inventory/" + itemId + "/stock-out")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(out)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentStock").value(8))
                .andExpect(jsonPath("$.data.status").value("LOW_STOCK"));

        // Over-issuing must fail cleanly with 400
        InventoryDtos.StockMovementRequest excessive = new InventoryDtos.StockMovementRequest();
        excessive.setQuantity(50);
        mockMvc.perform(post("/api/inventory/" + itemId + "/stock-out")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(excessive)))
                .andExpect(status().isBadRequest());

        InventoryDtos.StockMovementRequest in = new InventoryDtos.StockMovementRequest();
        in.setQuantity(30);
        mockMvc.perform(post("/api/inventory/" + itemId + "/stock-in")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(in)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentStock").value(38))
                .andExpect(jsonPath("$.data.status").value("ADEQUATE"));

        mockMvc.perform(get("/api/inventory/alerts/expiring?days=20")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.itemId == " + itemId + ")]").isNotEmpty());
    }

    @Test
    @DisplayName("Module 8 & 14: Biomedical waste lifecycle, persistent bin fill/reset, and immutable audit trail")
    void wasteAndAuditTrailEndToEnd() throws Exception {
        Integer wardId = wardRepository.findAll().get(0).getWardId();

        WasteDtos.BinRequest binReq = new WasteDtos.BinRequest();
        binReq.setBinCode("BIN-TST-" + System.currentTimeMillis() % 10000);
        binReq.setBinName("Test Isolation Waste Bin");
        binReq.setWasteCategory(WasteCategory.YELLOW_INFECTIOUS);
        binReq.setWardId(wardId);
        binReq.setCapacityKg(new BigDecimal("10.00"));

        MvcResult binRes = mockMvc.perform(post("/api/waste/bins")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(binReq)))
                .andExpect(status().isCreated())
                .andReturn();

        Long binId = objectMapper.readTree(binRes.getResponse().getContentAsString())
                .path("data").path("binId").asLong();

        WasteDtos.WasteLogRequest logReq = new WasteDtos.WasteLogRequest();
        logReq.setWardId(wardId);
        logReq.setWasteBinId(binId);
        logReq.setWasteCategory(WasteCategory.YELLOW_INFECTIOUS);
        logReq.setWeightKg(new BigDecimal("8.50"));

        MvcResult logRes = mockMvc.perform(post("/api/waste/logs")
                        .header("Authorization", "Bearer " + cleanerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(logReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fillPercentage").value(85))
                .andReturn();

        Long logId = objectMapper.readTree(logRes.getResponse().getContentAsString())
                .path("data").path("wasteLogId").asLong();

        mockMvc.perform(patch("/api/waste/logs/" + logId + "/dispose")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workflowStatus").value("DISPOSED"));

        // Audit trail accessible to ADMIN with logged actions, forbidden to ordinary CLEANING_STAFF
        mockMvc.perform(get("/api/audit?entityType=WASTE_LOG")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", not(empty())));

        mockMvc.perform(get("/api/audit")
                        .header("Authorization", "Bearer " + cleanerToken))
                .andExpect(status().isForbidden());
    }
}
