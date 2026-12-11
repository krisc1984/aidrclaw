package com.aidrclaw.api;

import com.aidrclaw.core.entity.FlowSession;
import com.aidrclaw.core.service.FlowSessionService;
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

    private final FlowSessionService flowSessionService;

    public SessionController(FlowSessionService flowSessionService) {
        this.flowSessionService = flowSessionService;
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