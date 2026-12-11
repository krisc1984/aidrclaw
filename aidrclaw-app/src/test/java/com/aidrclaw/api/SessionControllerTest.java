package com.aidrclaw.api;

import com.aidrclaw.core.entity.FlowSession;
import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.service.FlowSessionService;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SessionControllerTest {

    private MockMvc mockMvc;
    private FlowSessionService flowSessionService;
    private PluginManager pluginManager;

    @BeforeEach
    void setUp() {
        flowSessionService = mock(FlowSessionService.class);
        pluginManager = mock(PluginManager.class);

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
                .standaloneSetup(new SessionController(flowSessionService, pluginManager))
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
}