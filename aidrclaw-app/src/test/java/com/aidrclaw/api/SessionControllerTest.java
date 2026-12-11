package com.aidrclaw.api;

import com.aidrclaw.core.entity.FlowSession;
import com.aidrclaw.core.entity.QualityState;
import com.aidrclaw.core.entity.ReviewState;
import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.service.FlowSessionService;
import com.aidrclaw.plugin.PluginResult;
import com.aidrclaw.quality.agent.QualityInspectionAgent;
import com.aidrclaw.quality.model.QualityReport;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SessionControllerTest {

    private MockMvc mockMvc;
    private FlowSessionService flowSessionService;
    private PluginManager pluginManager;
    private QualityInspectionAgent qualityInspectionAgent;

    @BeforeEach
    void setUp() {
        flowSessionService = mock(FlowSessionService.class);
        pluginManager = mock(PluginManager.class);
        qualityInspectionAgent = mock(QualityInspectionAgent.class);

        FlowSession session = new FlowSession();
        session.setSessionId("session-001");
        session.setState("COMPLETED");
        session.setCustomerName("张三");
        session.setProductCode("fund");
        session.setQualityScore(88);
        session.setQualityPassed(true);
        session.setStartTime(LocalDateTime.now().minusMinutes(10));
        session.setEndTime(LocalDateTime.now());

        when(flowSessionService.listAll()).thenReturn(List.of(session));
        when(flowSessionService.findBySessionId("session-001")).thenReturn(Optional.of(session));
        when(flowSessionService.findBySessionId("missing")).thenReturn(Optional.empty());
        when(flowSessionService.create(any(FlowSession.class))).thenAnswer(invocation -> {
            FlowSession request = invocation.getArgument(0);
            request.setSessionId("generated-session");
            request.setStartTime(LocalDateTime.now());
            return request;
        });

        when(pluginManager.executePlugin(eq("flow-engine"), any())).thenAnswer(invocation -> {
            Map<String, Object> input = invocation.getArgument(1);
            String action = String.valueOf(input.get("action"));
            if ("start".equals(action)) {
                return PluginResult.success(Map.of(
                        "sessionId", input.get("sessionId"),
                        "processId", input.get("processId"),
                        "currentNodeId", "identity-verification"));
            }
            if ("status".equals(action)) {
                if ("unknown".equals(input.get("sessionId"))) {
                    return PluginResult.error(404, "会话没有运行中的流程实例：" + input.get("sessionId"));
                }
                return PluginResult.success(Map.of(
                        "sessionId", input.get("sessionId"),
                        "currentNodeId", "identity-verification"));
            }
            return PluginResult.error(404, "会话没有运行中的流程实例：" + input.get("sessionId"));
        });

        mockMvc = MockMvcBuilders
                .standaloneSetup(new SessionController(flowSessionService, pluginManager,
                        qualityInspectionAgent, new ObjectMapper()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/sessions/{id}/start 启动流程并把状态推进到 INITIALIZING")
    void testStartFlow() throws Exception {
        mockMvc.perform(post("/api/sessions/session-001/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"processId\":\"fund-product-recording\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentNodeId").value("identity-verification"))
                .andExpect(jsonPath("$.data.state").value("INITIALIZING"));

        verify(flowSessionService).updateState("session-001", "INITIALIZING", null);
    }

    @Test
    @DisplayName("缺少 processId 时启动返回 400")
    void testStartWithoutProcessId() throws Exception {
        mockMvc.perform(post("/api/sessions/session-001/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("GET /api/sessions/{id}/flow 返回当前节点")
    void testFlowStatus() throws Exception {
        mockMvc.perform(get("/api/sessions/session-001/flow"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentNodeId").value("identity-verification"));
    }

    @Test
    @DisplayName("GET /api/sessions/{id}/flow 无实例时返回 400")
    void testFlowStatusMissing() throws Exception {
        mockMvc.perform(get("/api/sessions/unknown/flow"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("GET /api/sessions 返回会话列表与时长")
    void testList() throws Exception {
        mockMvc.perform(get("/api/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].sessionId").value("session-001"))
                .andExpect(jsonPath("$.data[0].customerName").value("张三"))
                .andExpect(jsonPath("$.data[0].qualityScore").value(88))
                .andExpect(jsonPath("$.data[0].durationSeconds").isNumber());
    }

    @Test
    @DisplayName("GET /api/sessions/{id} 会话不存在返回 400")
    void testDetailMissing() throws Exception {
        mockMvc.perform(get("/api/sessions/missing"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("POST /api/sessions 创建会话")
    void testCreate() throws Exception {
        mockMvc.perform(post("/api/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"李四\",\"productCode\":\"insurance\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sessionId").value("generated-session"))
                .andExpect(jsonPath("$.data.customerName").value("李四"));
    }

    @Test
    @DisplayName("POST /api/sessions/{id}/recording 上传录制文件并把引用写回会话")
    void testUploadRecording() throws Exception {
        when(pluginManager.executePlugin(eq("local-storage"), any())).thenReturn(
                PluginResult.success(Map.of(
                        "fileId", 1001L,
                        "filePath", "/tmp/recording/session-001.webm",
                        "fileHash", "abc123",
                        "fileSize", 2048L)));

        MockMultipartFile file = new MockMultipartFile(
                "file", "session-001.webm", "video/webm", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/sessions/session-001/recording").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fileId").value(1001))
                .andExpect(jsonPath("$.data.fileHash").value("abc123"))
                .andExpect(jsonPath("$.data.playUrl")
                        .value("/api/sessions/session-001/recording"));

        verify(flowSessionService).attachRecording("session-001", 1001L,
                "/tmp/recording/session-001.webm", 2048L, "video/webm");
    }

    @Test
    @DisplayName("POST /api/sessions/{id}/inspect 质检通过：写 PASSED 与分数")
    void testInspect() throws Exception {
        QualityReport report = QualityReport.builder()
                .sessionId("session-001")
                .score(72)
                .passed(true)
                .applicable(true)
                .build();
        when(qualityInspectionAgent.inspect("session-001")).thenReturn(report);

        mockMvc.perform(post("/api/sessions/session-001/inspect"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qualityState").value("PASSED"))
                .andExpect(jsonPath("$.data.score").value(72))
                .andExpect(jsonPath("$.data.passed").value(true));

        verify(flowSessionService).saveQuality(eq("session-001"), eq(QualityState.PASSED),
                eq(72), eq(true), any());
    }

    @Test
    @DisplayName("质检不适用时记为 SKIPPED，不写分数也不算不通过")
    void testInspectSkipped() throws Exception {
        QualityReport report = QualityReport.builder()
                .sessionId("session-001")
                .applicable(false)
                .reason("未找到对话状态，无可质检内容")
                .build();
        when(qualityInspectionAgent.inspect("session-001")).thenReturn(report);

        mockMvc.perform(post("/api/sessions/session-001/inspect"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qualityState").value("SKIPPED"))
                .andExpect(jsonPath("$.data.score").doesNotExist())
                .andExpect(jsonPath("$.data.passed").doesNotExist());

        verify(flowSessionService).saveQuality(eq("session-001"), eq(QualityState.SKIPPED),
                isNull(), isNull(), any());
    }

    @Test
    @DisplayName("质检不通过时记为 FAILED")
    void testInspectFailed() throws Exception {
        QualityReport report = QualityReport.builder()
                .sessionId("session-001")
                .score(40)
                .passed(false)
                .applicable(true)
                .reason("命中违规词：保本")
                .build();
        when(qualityInspectionAgent.inspect("session-001")).thenReturn(report);

        mockMvc.perform(post("/api/sessions/session-001/inspect"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.qualityState").value("FAILED"))
                .andExpect(jsonPath("$.data.passed").value(false));
    }

    @Test
    @DisplayName("POST /api/sessions/{id}/assets 只返回 fileId，不改录制字段")
    void testUploadAsset() throws Exception {
        when(pluginManager.executePlugin(eq("local-storage"), any())).thenReturn(
                PluginResult.success(Map.of(
                        "fileId", 77L,
                        "filePath", "/tmp/asset/id-card.jpg",
                        "fileHash", "deadbeef",
                        "fileSize", 512L)));

        MockMultipartFile file = new MockMultipartFile(
                "file", "id-card.jpg", "image/jpeg", new byte[]{9, 9});

        mockMvc.perform(multipart("/api/sessions/session-001/assets").file(file)
                        .param("type", "id-card"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fileId").value(77))
                .andExpect(jsonPath("$.data.type").value("id-card"))
                .andExpect(jsonPath("$.data.playUrl").doesNotExist());

        verify(flowSessionService, never()).attachRecording(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("start / advance 会把 inputs 透传给流程插件")
    @SuppressWarnings("unchecked")
    void testInputsPassedToFlowPlugin() throws Exception {
        when(pluginManager.executePlugin(eq("flow-engine"), argThat(input -> input != null
                && "advance".equals(input.get("action")))))
                .thenReturn(PluginResult.success(Map.of(
                        "sessionId", "session-001",
                        "currentNodeId", "risk-assessment",
                        "processState", "RUNNING",
                        "success", true)));

        mockMvc.perform(post("/api/sessions/session-001/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"processId\":\"fund-product-recording\"," +
                                "\"inputs\":{\"image1FileId\":2,\"image2FileId\":3}}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/sessions/session-001/advance")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inputs\":{\"audioFileId\":9}}"))
                .andExpect(status().isOk());

        ArgumentCaptor<Map<String, Object>> captor =
                (ArgumentCaptor<Map<String, Object>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(Map.class);
        verify(pluginManager, times(2)).executePlugin(eq("flow-engine"), captor.capture());
        List<Map<String, Object>> calls = captor.getAllValues();

        assertThat(calls.get(0)).containsEntry("action", "start");
        Map<String, Object> startInputs = (Map<String, Object>) calls.get(0).get("inputs");
        assertThat(startInputs)
                .containsEntry("image1FileId", 2)
                .containsEntry("image2FileId", 3);
        Map<String, Object> advanceInputs = (Map<String, Object>) calls.get(1).get("inputs");
        assertThat(advanceInputs).containsEntry("audioFileId", 9);
    }

    @Test
    @DisplayName("GET /api/sessions/{id}/recording 无录制文件时返回 400")
    void testDownloadRecordingMissing() throws Exception {
        mockMvc.perform(get("/api/sessions/session-001/recording"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("POST /api/sessions/{id}/review 落库复核结论并返回状态")
    @SuppressWarnings("unchecked")
    void testReviewApprove() throws Exception {
        FlowSession reviewed = new FlowSession();
        reviewed.setSessionId("session-001");
        reviewed.setQualityState(QualityState.PASSED);
        reviewed.setQualityScore(88);
        reviewed.setReviewState(ReviewState.APPROVED);
        reviewed.setReviewComment("录像完整，话术合规");
        reviewed.setReviewer("李四");
        reviewed.setReviewedAt(LocalDateTime.now());

        when(flowSessionService.saveReview(eq("session-001"), eq(ReviewState.APPROVED),
                eq("录像完整，话术合规"), eq("李四"))).thenReturn(reviewed);

        mockMvc.perform(post("/api/sessions/session-001/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"approve\",\"comment\":\"录像完整，话术合规\"," +
                                "\"reviewer\":\"李四\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewState").value("APPROVED"))
                .andExpect(jsonPath("$.data.reviewer").value("李四"))
                .andExpect(jsonPath("$.data.qualityState").value("PASSED"));
    }

    @Test
    @DisplayName("POST /api/sessions/{id}/review 对不适用质检的会话返回 400")
    void testReviewRejectsSkippedQuality() throws Exception {
        FlowSession skipped = new FlowSession();
        skipped.setSessionId("skipped-001");
        skipped.setQualityState(QualityState.SKIPPED);
        when(flowSessionService.findBySessionId("skipped-001")).thenReturn(Optional.of(skipped));
        when(flowSessionService.saveReview(eq("skipped-001"), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("该会话质检状态为 SKIPPED，没有可复核的质检结论"));

        mockMvc.perform(post("/api/sessions/skipped-001/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"approve\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("POST /api/sessions/{id}/review 缺 decision 时返回 400")
    void testReviewMissingDecision() throws Exception {
        mockMvc.perform(post("/api/sessions/session-001/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}