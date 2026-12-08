package com.smarthospital;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthospital.dto.EquipmentRequest;
import com.smarthospital.dto.LoginRequest;
import com.smarthospital.dto.MaintenanceLogRequest;
import com.smarthospital.model.enums.EquipmentCategory;
import com.smarthospital.model.enums.EquipmentCondition;
import com.smarthospital.model.enums.EquipmentStatus;
import com.smarthospital.model.enums.MaintenanceType;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class EquipmentManagementTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String adminToken;

    @BeforeEach
    void setupToken() throws Exception {
        LoginRequest login = new LoginRequest("admin@hospital.com", "Admin@123456");
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        adminToken = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    @Test
    @DisplayName("Equipment CRUD, Stats, Overdue Maintenance Detection, Maintenance Log & History")
    void testEquipmentLifecycle() throws Exception {
        // 1. Stats
        mockMvc.perform(get("/api/equipment/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalEquipment").isNumber())
                .andExpect(jsonPath("$.data.overdueMaintenanceCount").isNumber());

        // 2. Create Equipment with locationName
        EquipmentRequest req = new EquipmentRequest();
        req.setEquipmentCode("EQ-UNIT-901");
        req.setName("Zoll Biphasic AED");
        req.setCategory(EquipmentCategory.DEFIBRILLATOR);
        req.setSerialNumber("SN-ZOLL-901");
        req.setStatus(EquipmentStatus.AVAILABLE);
        req.setCondition(EquipmentCondition.EXCELLENT);
        req.setLocationName("Cardiac ICU Bay 1");
        req.setNextMaintenanceDue(LocalDate.now().plusMonths(6));

        MvcResult createRes = mockMvc.perform(post("/api/equipment")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.equipmentCode").value("EQ-UNIT-901"))
                .andExpect(jsonPath("$.data.locationName").value("Cardiac ICU Bay 1"))
                .andReturn();

        Long eqId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("equipmentId").asLong();

        // 3. Record Maintenance with conditionAfter
        MaintenanceLogRequest mReq = new MaintenanceLogRequest();
        mReq.setMaintenanceType(MaintenanceType.PREVENTIVE_PLANNED);
        mReq.setStatus("SUCCESSFUL_PASSED");
        mReq.setCost(new BigDecimal("195.00"));
        mReq.setNextScheduledDate(LocalDate.now().plusMonths(6));
        mReq.setConditionAfter(EquipmentCondition.EXCELLENT);
        mReq.setRemarks("Calibration verified.");

        mockMvc.perform(post("/api/equipment/" + eqId + "/maintenance")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(mReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESSFUL_PASSED"));

        // 4. Verify History
        mockMvc.perform(get("/api/equipment/" + eqId + "/history")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));

        // 5. Auto-detect maintenance due
        mockMvc.perform(post("/api/equipment/detect-maintenance-due")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }
}
