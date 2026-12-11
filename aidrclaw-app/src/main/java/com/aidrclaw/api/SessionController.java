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
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 双录会话接口：管理后台「录制记录」与客户端双录页的数据来源
 */
@Slf4j
@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    /** 流程引擎插件 ID，与 aidrclaw-plugins-flow 的 FlowPlugin 保持一致 */
    private static final String FLOW_PLUGIN_ID = "flow-engine";
    /** 保存录制文件用的存储插件 ID */
    private static final String STORAGE_PLUGIN_ID = "local-storage";

    private final FlowSessionService flowSessionService;
    private final PluginManager pluginManager;
    private final QualityInspectionAgent qualityInspectionAgent;
    private final ObjectMapper objectMapper;

    public SessionController(FlowSessionService flowSessionService,
                             PluginManager pluginManager,
                             QualityInspectionAgent qualityInspectionAgent,
                             ObjectMapper objectMapper) {
        this.flowSessionService = flowSessionService;
        this.pluginManager = pluginManager;
        this.qualityInspectionAgent = qualityInspectionAgent;
        this.objectMapper = objectMapper;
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
        return ApiResponse.ok(toView(session, true));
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

        Map<String, Object> pluginInput = new LinkedHashMap<>();
        pluginInput.put("action", "start");
        pluginInput.put("sessionId", session.getSessionId());
        pluginInput.put("processId", processId);
        Map<String, Object> inputs = readInputs(body);
        if (!inputs.isEmpty()) {
            pluginInput.put("inputs", inputs);
        }

        PluginResult result = pluginManager.executePlugin(FLOW_PLUGIN_ID, pluginInput);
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
     * 推进一个节点。
     *
     * <p>body 可选，形如 {@code {"inputs": {"image1FileId": 12, "image2FileId": 13}}}，
     * 用于人工环节（如上传人脸照）后再让 AI 节点执行。</p>
     */
    @PostMapping("/{sessionId}/advance")
    public ApiResponse<Map<String, Object>> advance(@PathVariable String sessionId,
                                                    @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> pluginInput = new LinkedHashMap<>();
        pluginInput.put("action", "advance");
        pluginInput.put("sessionId", sessionId);
        Map<String, Object> inputs = readInputs(body);
        if (!inputs.isEmpty()) {
            pluginInput.put("inputs", inputs);
        }

        PluginResult result = pluginManager.executePlugin(FLOW_PLUGIN_ID, pluginInput);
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

    /**
     * 上传录制文件：交给存储插件落盘，并把文件引用写回会话
     */
    @PostMapping("/{sessionId}/recording")
    public ApiResponse<Map<String, Object>> uploadRecording(@PathVariable String sessionId,
                                                            @RequestParam("file") MultipartFile file) {
        FlowSession session = requireSession(sessionId);
        Map<String, Object> saved = saveToStorage(session.getSessionId(), file, "recording");

        flowSessionService.attachRecording(session.getSessionId(),
                (Long) saved.get("fileId"), (String) saved.get("filePath"),
                (Long) saved.get("fileSize"), (String) saved.get("mimeType"));
        log.info("会话 {} 录制文件已保存：{}（{} bytes）",
                sessionId, saved.get("fileHash"), saved.get("fileSize"));

        Map<String, Object> data = new LinkedHashMap<>(saved);
        data.remove("filePath");
        data.remove("mimeType");
        data.put("sessionId", sessionId);
        data.put("playUrl", "/api/sessions/" + sessionId + "/recording");
        return ApiResponse.ok(data);
    }

    /**
     * 上传会话附件（身份证照、自拍、音频等）。
     *
     * <p>与录制文件分开：不写 recording_* 字段，只返回 fileId，
     * 由调用方以 {@code {"image1FileId": ...}} 的形式在 start/advance 时传给节点。</p>
     */
    @PostMapping("/{sessionId}/assets")
    public ApiResponse<Map<String, Object>> uploadAsset(@PathVariable String sessionId,
                                                        @RequestParam("file") MultipartFile file,
                                                        @RequestParam(value = "type", required = false) String type) {
        FlowSession session = requireSession(sessionId);
        String businessType = type == null || type.isBlank() ? "asset" : type;
        Map<String, Object> saved = saveToStorage(session.getSessionId(), file, businessType);

        Map<String, Object> data = new LinkedHashMap<>(saved);
        data.remove("filePath");
        data.put("sessionId", sessionId);
        data.put("type", businessType);
        return ApiResponse.ok(data);
    }

    /**
     * 提交人工复核结论。
     *
     * <p>body 形如 {@code {"decision": "approve|reject", "comment": "…", "reviewer": "张三"}}，
     * 只有质检状态为 PASSED / FAILED 的会话才允许复核。</p>
     */
    @PostMapping("/{sessionId}/review")
    public ApiResponse<Map<String, Object>> review(@PathVariable String sessionId,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        requireSession(sessionId);
        ReviewState reviewState = ReviewState.fromDecision(body != null ? asString(body.get("decision")) : null);
        String comment = body != null ? asString(body.get("comment")) : null;
        String reviewer = body != null ? asString(body.get("reviewer")) : null;

        FlowSession updated = flowSessionService.saveReview(sessionId, reviewState, comment, reviewer);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", sessionId);
        data.put("qualityState", updated.getQualityState() != null
                ? updated.getQualityState().name() : QualityState.PENDING.name());
        data.put("qualityScore", updated.getQualityScore());
        data.put("reviewState", updated.getReviewState().name());
        data.put("reviewComment", updated.getReviewComment());
        data.put("reviewer", updated.getReviewer());
        data.put("reviewedAt", updated.getReviewedAt());
        return ApiResponse.ok(data);
    }

    private FlowSession requireSession(String sessionId) {
        return flowSessionService.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在：" + sessionId));
    }

    /**
     * 把上传文件交给存储插件落盘，返回 fileId / filePath / fileSize / fileHash / mimeType。
     */
    private Map<String, Object> saveToStorage(String sessionId, MultipartFile file, String businessType) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件为空");
        }
        String mime = file.getContentType() != null
                ? file.getContentType() : "application/octet-stream";
        try (InputStream in = file.getInputStream()) {
            PluginResult result = pluginManager.executePlugin(STORAGE_PLUGIN_ID, Map.of(
                    "action", "save",
                    "data", in,
                    "businessType", businessType,
                    "businessId", sessionId,
                    "mimeType", mime));
            if (!result.isSuccess()) {
                throw new IllegalStateException("保存文件失败：" + result.getErrorMessage());
            }
            Map<String, Object> saved = new LinkedHashMap<>();
            saved.put("fileId", result.getData("fileId", Long.class));
            saved.put("filePath", result.getData("filePath", String.class));
            saved.put("fileSize", result.getData("fileSize", Long.class));
            saved.put("fileHash", result.getData("fileHash", String.class));
            saved.put("mimeType", mime);
            return saved;
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.error("上传文件失败：sessionId={}, type={}", sessionId, businessType, e);
            throw new IllegalStateException("上传文件失败：" + e.getMessage(), e);
        }
    }

    /**
     * 回放/下载录制文件
     */
    @GetMapping("/{sessionId}/recording")
    public ResponseEntity<Resource> downloadRecording(@PathVariable String sessionId) {
        FlowSession session = flowSessionService.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在：" + sessionId));

        if (session.getRecordingPath() == null) {
            throw new IllegalArgumentException("该会话还没有录制文件");
        }
        File file = new File(session.getRecordingPath());
        if (!file.exists()) {
            throw new IllegalArgumentException("录制文件已不存在：" + session.getRecordingPath());
        }

        MediaType mediaType = session.getRecordingMime() != null
                ? MediaType.parseMediaType(session.getRecordingMime())
                : MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + file.getName() + "\"")
                .contentLength(file.length())
                .contentType(mediaType)
                .body(new FileSystemResource(file));
    }

    /**
     * 触发质检并把结果落库
     */
    @PostMapping("/{sessionId}/inspect")
    public ApiResponse<Map<String, Object>> inspect(@PathVariable String sessionId) {
        FlowSession session = flowSessionService.findBySessionId(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在：" + sessionId));

        QualityReport report = qualityInspectionAgent.inspect(session.getSessionId());
        QualityState state = QualityState.fromReport(report);
        boolean applicable = state == QualityState.PASSED || state == QualityState.FAILED;

        String reportJson = null;
        try {
            reportJson = objectMapper.writeValueAsString(report);
        } catch (Exception e) {
            log.warn("质检报告序列化失败：{}", e.getMessage());
        }
        flowSessionService.saveQuality(session.getSessionId(), state,
                applicable ? report.getScore() : null,
                applicable ? report.getPassed() : null,
                reportJson);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", sessionId);
        data.put("qualityState", state.name());
        data.put("score", applicable ? report.getScore() : null);
        data.put("passed", applicable ? report.getPassed() : null);
        data.put("reason", report.getReason());
        data.put("violations", report.getViolations());
        return ApiResponse.ok(data);
    }

    private Map<String, Object> toView(FlowSession session) {
        return toView(session, false);
    }

    private Map<String, Object> toView(FlowSession session, boolean withReport) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("sessionId", session.getSessionId());
        item.put("state", session.getState());
        item.put("result", session.getResult());
        item.put("customerName", session.getCustomerName());
        item.put("productCode", session.getProductCode());
        item.put("qualityScore", session.getQualityScore());
        item.put("qualityPassed", session.getQualityPassed());
        item.put("qualityState", session.getQualityState() != null
                ? session.getQualityState().name() : QualityState.PENDING.name());
        item.put("reviewState", session.getReviewState() != null
                ? session.getReviewState().name() : ReviewState.PENDING.name());
        item.put("reviewComment", session.getReviewComment());
        item.put("reviewer", session.getReviewer());
        item.put("reviewedAt", session.getReviewedAt());
        item.put("hasRecording", session.getRecordingPath() != null);
        item.put("recordingSize", session.getRecordingSize());
        item.put("playUrl", session.getRecordingPath() != null
                ? "/api/sessions/" + session.getSessionId() + "/recording" : null);
        item.put("startTime", session.getStartTime());
        item.put("endTime", session.getEndTime());
        item.put("durationSeconds", durationSeconds(session));

        Map<String, Object> report = parseReport(session.getQualityReport());
        if (report != null) {
            item.put("qualityReason", report.get("reason"));
            Object violations = report.get("violations");
            item.put("violationCount", violations instanceof List<?> list ? list.size() : 0);
            if (withReport) {
                item.put("qualityReport", report);
            }
        }
        return item;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseReport(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            log.warn("质检报告解析失败：{}", e.getMessage());
            return null;
        }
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

    @SuppressWarnings("unchecked")
    private Map<String, Object> readInputs(Map<String, Object> body) {
        if (body == null) {
            return Map.of();
        }
        Object raw = body.get("inputs");
        return raw instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private String asString(Object value) {
        return value != null ? value.toString() : null;
    }
}