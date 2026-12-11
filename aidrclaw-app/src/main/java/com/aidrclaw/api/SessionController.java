package com.aidrclaw.api;

import com.aidrclaw.core.entity.FlowSession;
import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.service.FlowSessionService;
import com.aidrclaw.plugin.PluginResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 双录会话接口：管理后台「录制记录」与客户端双录页的数据来源
 */
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    /** 流程引擎插件 ID，与 aidrclaw-plugins-flow 的 FlowPlugin 保持一致 */
    private static final String FLOW_PLUGIN_ID = "flow-engine";

    private final FlowSessionService flowSessionService;
    private final PluginManager pluginManager;

    public SessionController(FlowSessionService flowSessionService, PluginManager pluginManager) {
        this.flowSessionService = flowSessionService;
        this.pluginManager = pluginManager;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (FlowSession session : flowSessionService.listAll()) {
            items.add(toView(session));
        }
        return ApiResponse.ok(items);
    }

    @GetMapping("/{sessionId}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable String sessionId) {
        FlowSession session = flowSessionService.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在：" + sessionId));
        return ApiResponse.ok(toView(session));
    }

    /**
     * 启动会话的流程实例：调用 flow-engine 插件，并把会话状态推进到 INITIALIZING
     */
    @PostMapping("/{sessionId}/start")
    public ApiResponse<Map<String, Object>> start(@PathVariable String sessionId,
                                                  @RequestBody(required = false) Map<String, Object> body) {
        FlowSession session = flowSessionService.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在：" + sessionId));

        String processId = asString(body != null ? body.get("processId") : null);
        if (processId == null || processId.isBlank()) {
            throw new IllegalArgumentException("缺少 processId 参数");
        }

        PluginResult result = pluginManager.executePlugin(FLOW_PLUGIN_ID, Map.of(
                "action", "start",
                "sessionId", session.getSessionId(),
                "processId", processId));
        if (!result.isSuccess()) {
            throw new IllegalArgumentException(result.getErrorMessage());
        }

        flowSessionService.updateState(session.getSessionId(), "INITIALIZING", null);

        Map<String, Object> data = new LinkedHashMap<>(result.getData());
        data.put("state", "INITIALIZING");
        return ApiResponse.ok(data);
    }

    /**
     * 查询会话流程实例的当前节点与历史
     */
    @GetMapping("/{sessionId}/flow")
    public ApiResponse<Map<String, Object>> flowStatus(@PathVariable String sessionId) {
        PluginResult result = pluginManager.executePlugin(FLOW_PLUGIN_ID, Map.of(
                "action", "status",
                "sessionId", sessionId));
        if (!result.isSuccess()) {
            throw new IllegalArgumentException(result.getErrorMessage());
        }
        return ApiResponse.ok(result.getData());
    }

    /**
     * 推进一个节点
     */
    @PostMapping("/{sessionId}/advance")
    public ApiResponse<Map<String, Object>> advance(@PathVariable String sessionId) {
        PluginResult result = pluginManager.executePlugin(FLOW_PLUGIN_ID, Map.of(
                "action", "advance",
                "sessionId", sessionId));
        if (!result.isSuccess()) {
            throw new IllegalArgumentException(result.getErrorMessage());
        }
        return ApiResponse.ok(result.getData());
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        FlowSession request = new FlowSession();
        if (body != null) {
            request.setSessionId(asString(body.get("sessionId")));
            request.setCustomerName(asString(body.get("customerName")));
            request.setProductCode(asString(body.get("productCode")));
            request.setState(asString(body.get("state")));
        }
        FlowSession created = flowSessionService.create(request);
        return ApiResponse.ok(toView(created));
    }

    private Map<String, Object> toView(FlowSession session) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("sessionId", session.getSessionId());
        item.put("state", session.getState());
        item.put("result", session.getResult());
        item.put("customerName", session.getCustomerName());
        item.put("productCode", session.getProductCode());
        item.put("qualityScore", session.getQualityScore());
        item.put("qualityPassed", session.getQualityPassed());
        item.put("startTime", session.getStartTime());
        item.put("endTime", session.getEndTime());
        item.put("durationSeconds", durationSeconds(session));
        return item;
    }

    private Long durationSeconds(FlowSession session) {
        if (session.getStartTime() == null) {
            return null;
        }
        if (session.getEndTime() != null) {
            return Duration.between(session.getStartTime(), session.getEndTime()).getSeconds();
        }
        return Duration.between(session.getStartTime(), java.time.LocalDateTime.now()).getSeconds();
    }

    private String asString(Object value) {
        return value != null ? value.toString() : null;
    }
}