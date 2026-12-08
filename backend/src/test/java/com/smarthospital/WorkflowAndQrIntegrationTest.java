package com.smarthospital;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthospital.dto.LoginRequest;
import com.smarthospital.dto.QrActionRequest;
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

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class WorkflowAndQrIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    private String adminToken;
    private String supervisorToken;

    @BeforeEach
    void setupTokens() throws Exception {
        adminToken = loginAndGetToken("admin@hospital.com", "Admin@123456");
        supervisorToken = loginAndGetToken("supervisor@hospital.com", "Supervisor@123456");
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
    @DisplayName("Module 9 & Settings: Staff directory, unified tasks, workload and persistent settings")
    void staffTasksAndSettingsLifecycle() throws Exception {
        Map<String, String> staffReq = Map.of(
                "employeeId", "EMP-TST-" + System.currentTimeMillis() % 10000,
                "email", "staff." + (System.currentTimeMillis() % 10000) + "@hospital.com",
                "firstName", "Arjun",
                "lastName", "Verma",
                "department", "Sanitation Services",
                "roleCode", "CLEANING_STAFF"
        );

        MvcResult staffRes = mockMvc.perform(post("/api/staff")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(staffReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.roleCode").value("CLEANING_STAFF"))
                .andReturn();

        Long userId = objectMapper.readTree(staffRes.getResponse().getContentAsString())
                .path("data").path("userId").asLong();

        Map<String, Object> taskReq = Map.of(
                "taskType", "TERMINAL_ROOM_CLEAN",
                "priority", "URGENT",
                "assignedToUserId", userId,
                "locationName", "Isolation Bay Testing"
        );
        MvcResult taskRes = mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(taskReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("ASSIGNED"))
                .andReturn();

        Long taskId = objectMapper.readTree(taskRes.getResponse().getContentAsString())
                .path("data").path("taskId").asLong();

        mockMvc.perform(patch("/api/tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "COMPLETED", "notes", "Done cleanly"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(get("/api/tasks/workload")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalTasks", greaterThanOrEqualTo(1)));

        mockMvc.perform(put("/api/settings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("inventory.expiry_warning_days", "45"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.settingKey=='inventory.expiry_warning_days')].settingValue").value(hasItem("45")));
    }

    @Test
    @DisplayName("Module 3 & 4: Cleaning checklists, recurring schedules, missed detection & DB-backed QR scans")
    void cleaningChecklistsSchedulesAndDbQrScans() throws Exception {
        Map<String, Object> checklistBody = Map.of(
                "checklistName", "Isolation Suite Audit",
                "items", List.of(
                        Map.of("key", "rails", "label", "Disinfect bed rails", "required", true, "checked", true),
                        Map.of("key", "floor", "label", "Mop floor with quat", "required", true, "checked", true)
                )
        );

        MvcResult chkRes = mockMvc.perform(post("/api/cleaning/checklists")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checklistBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.allRequiredPassed").value(true))
                .andExpect(jsonPath("$.data.completionPercentage").value(100.0))
                .andReturn();

        Long chkId = objectMapper.readTree(chkRes.getResponse().getContentAsString())
                .path("data").path("checklistId").asLong();

        mockMvc.perform(post("/api/cleaning/checklists/" + chkId + "/verify")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("notes", "Verified by supervisor"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verifiedAt").isNotEmpty());

        Map<String, Object> schBody = Map.of(
                "scheduleName", "OT UV-C Weekly Sterilization",
                "locationType", "ROOM",
                "cleaningMethod", "UVC_IRRADIATION",
                "frequencyHours", 24,
                "isDeepCleaning", true
        );
        MvcResult schRes = mockMvc.perform(post("/api/cleaning/schedules")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(schBody)))
                .andExpect(status().isCreated())
                .andReturn();

        Long schId = objectMapper.readTree(schRes.getResponse().getContentAsString())
                .path("data").path("scheduleId").asLong();

        mockMvc.perform(post("/api/cleaning/schedules/" + schId + "/execute")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.generatedTask.taskCode").isNotEmpty());

        mockMvc.perform(get("/api/cleaning/missed")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.overdueTasksCount").isNumber());

        // DB-backed QR Lookup & Action + Scan Log
        mockMvc.perform(get("/api/qr/lookup/BIN-ICU-01")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resourceType").value("WASTE_BIN"));

        QrActionRequest qrAct = new QrActionRequest();
        qrAct.setQrCodeIdentifier("BIN-ICU-01");
        qrAct.setAction("EMPTY_BIN");
        qrAct.setNotes("Cleared and relined bin");
        mockMvc.perform(post("/api/qr/action")
                        .header("Authorization", "Bearer " + supervisorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(qrAct)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE_NORMAL"));

        mockMvc.perform(get("/api/qr/scans")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", not(empty())));

        mockMvc.perform(get("/api/qr/history/BIN-ICU-01")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].actionType").isNotEmpty());
    }
}
