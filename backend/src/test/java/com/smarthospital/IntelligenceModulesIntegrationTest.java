package com.smarthospital;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smarthospital.dto.LoginRequest;
import com.smarthospital.model.Room;
import com.smarthospital.model.Task;
import com.smarthospital.model.User;
import com.smarthospital.model.enums.ReadinessStatus;
import com.smarthospital.model.enums.TaskPriority;
import com.smarthospital.model.enums.TaskStatus;
import com.smarthospital.model.enums.TaskType;
import com.smarthospital.repository.RoomRepository;
import com.smarthospital.repository.TaskRepository;
import com.smarthospital.repository.UserRepository;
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

import java.time.LocalDateTime;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class IntelligenceModulesIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoomRepository roomRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private WardRepository wardRepository;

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
    @DisplayName("Module 10: Room Readiness strictly blocks READY_FOR_USE when cleaning/hygiene checks are incomplete")
    void roomReadinessBlocksIncompleteHygiene() throws Exception {
        Room room = roomRepository.findByQrCodeIdentifier("ROOM-305")
                .orElseGet(() -> roomRepository.findAll().get(0));
        User admin = userRepository.findByEmail("admin@hospital.com").orElseThrow();

        room.setReadinessStatus(ReadinessStatus.DIRTY_PENDING_CLEAN);
        roomRepository.save(room);

        Task blockerTask = new Task();
        blockerTask.setTaskCode("TSK-BLK-" + (System.currentTimeMillis() % 10000));
        blockerTask.setTaskType(TaskType.TERMINAL_ROOM_CLEAN);
        blockerTask.setPriority(TaskPriority.URGENT);
        blockerTask.setStatus(TaskStatus.PENDING);
        blockerTask.setTargetRoom(room);
        blockerTask.setTargetWard(room.getWard());
        blockerTask.setAssignedBy(admin);
        blockerTask.setScheduledStartTime(LocalDateTime.now());
        blockerTask = taskRepository.save(blockerTask);

        // Must be blocked!
        mockMvc.perform(post("/api/readiness/rooms/" + room.getRoomId() + "/mark-ready")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Readiness verification failed")));

        // Clear blocker and set clean
        blockerTask.setStatus(TaskStatus.COMPLETED);
        taskRepository.save(blockerTask);
        room.setReadinessStatus(ReadinessStatus.DISINFECTION_IN_PROGRESS);
        roomRepository.save(room);
        // Strict mark-ready still rejects DISINFECTION_IN_PROGRESS until completed cleanly via workflow or clean status
        mockMvc.perform(post("/api/readiness/rooms/" + room.getRoomId() + "/mark-ready")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isBadRequest());

        room.setReadinessStatus(ReadinessStatus.READY_FOR_USE);
        roomRepository.save(room);

        mockMvc.perform(post("/api/readiness/rooms/" + room.getRoomId() + "/mark-ready")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.computedReady").value(true))
                .andExpect(jsonPath("$.data.readinessScore").value(100.0));

        mockMvc.perform(get("/api/readiness/history?roomId=" + room.getRoomId())
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", not(empty())));
    }

    @Test
    @DisplayName("Modules 11, 12, 13, 15: Ward hygiene, Smart Alerts, Live Dashboard and All 8 Analytics Domains")
    void wardHygieneAlertsDashboardAndAnalytics() throws Exception {
        Integer wardId = wardRepository.findAll().get(0).getWardId();

        // Ward hygiene comparison & snapshot
        mockMvc.perform(get("/api/ward-hygiene")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", not(empty())))
                .andExpect(jsonPath("$.data[0].hygieneScore").isNumber());

        mockMvc.perform(post("/api/ward-hygiene/snapshot")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/ward-hygiene/" + wardId)
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.historicalTrend", not(empty())));

        // Smart Alerts evaluate -> acknowledge -> resolve
        mockMvc.perform(post("/api/system-alerts/evaluate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAlerts", greaterThanOrEqualTo(1)));

        MvcResult listRes = mockMvc.perform(get("/api/system-alerts?status=ACTIVE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        Long alertId = objectMapper.readTree(listRes.getResponse().getContentAsString())
                .path("data").get(0).path("alertId").asLong();

        mockMvc.perform(patch("/api/system-alerts/" + alertId + "/acknowledge")
                        .header("Authorization", "Bearer " + supervisorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACKNOWLEDGED"));

        mockMvc.perform(patch("/api/system-alerts/" + alertId + "/resolve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("resolutionNotes", "Verified cleared"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"));

        // Smart Hospital Dashboard
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalWards", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.overallHygieneScore").isNumber())
                .andExpect(jsonPath("$.data.wardHygieneBreakdown", not(empty())));

        // All 8 Analytics Domains
        mockMvc.perform(get("/api/analytics/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cleaningPerformance").exists())
                .andExpect(jsonPath("$.data.wardHygiene").exists())
                .andExpect(jsonPath("$.data.linenUsage").exists())
                .andExpect(jsonPath("$.data.equipmentUtilization").exists())
                .andExpect(jsonPath("$.data.inventoryConsumption").exists())
                .andExpect(jsonPath("$.data.maintenanceAnalytics").exists())
                .andExpect(jsonPath("$.data.wasteGeneration").exists())
                .andExpect(jsonPath("$.data.staffProductivity").exists());
    }
}
