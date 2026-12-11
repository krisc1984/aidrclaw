package com.aidrclaw.plugin.flow;

import com.aidrclaw.core.process.ProcessDefinition;
import com.aidrclaw.core.process.ProcessDefinitionLoader;
import com.aidrclaw.core.process.NodeExecutor;
import com.aidrclaw.core.process.ProcessEngine;
import com.aidrclaw.core.process.ProcessInstance;
import com.aidrclaw.core.process.ProcessNode;
import com.aidrclaw.core.service.FlowSessionService;
import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginMetadata;
import com.aidrclaw.plugin.PluginResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流程引擎插件
 *
 * <p>把 core 的 {@link ProcessEngine} 以插件形式暴露给插件管理与编排层，
 * 支持的 action：
 * <ul>
 *     <li>{@code list} - 列出 classpath 中全部流程定义</li>
 *     <li>{@code detail} - 查看单个流程定义（含节点）</li>
 *     <li>{@code start} - 为某会话启动流程实例</li>
 *     <li>{@code status} - 查询会话流程实例的当前节点与历史</li>
 *     <li>{@code advance} - 执行当前节点并推进流程</li>
 * </ul>
 */
@Slf4j
@Component
public class FlowPlugin implements Plugin {

    public static final String PLUGIN_ID = "flow-engine";

    private final ProcessDefinitionLoader definitionLoader;
    private final ProcessEngine processEngine;
    private final FlowSessionService flowSessionService;

    public FlowPlugin(ProcessDefinitionLoader definitionLoader,
                      ProcessEngine processEngine,
                      FlowSessionService flowSessionService) {
        this.definitionLoader = definitionLoader;
        this.processEngine = processEngine;
        this.flowSessionService = flowSessionService;
    }

    @Override
    public void init(PluginContext context) {
        // 无额外配置，流程定义通过 classpath:processes/*.yml 扫描
        int count = definitionLoader.listDefinitions().size();
        log.info("FlowPlugin 初始化完成，可用流程定义 {} 个", count);
    }

    @Override
    public PluginResult execute(PluginContext context) {
        String action = context.getInputString("action");
        if (action == null) {
            action = "list";
        }

        try {
            switch (action) {
                case "list":
                    return listDefinitions();
                case "detail":
                    return definitionDetail(context.getInputString("processId"));
                case "start":
                    return startProcess(context.getInputString("sessionId"),
                            context.getInputString("processId"), readInputs(context));
                case "status":
                    return processStatus(context.getInputString("sessionId"));
                case "advance":
                    return advance(context.getInputString("sessionId"), readInputs(context));
                default:
                    return PluginResult.error(400, "不支持的 action：" + action);
            }
        } catch (Exception e) {
            log.error("流程插件执行失败：action={}", action, e);
            return PluginResult.error("流程插件执行失败：" + e.getMessage());
        }
    }

    /**
     * 从插件输入里取出会话级媒体输入（inputs）。
     *
     * <p>约定：值为 map 的 {@code inputs} 字段，形如
     * {@code {"image1FileId": 12, "image2FileId": 13}}，由 NodeExecutor 在节点执行时
     * 通过 storage 插件转成 byte[] 传给 AI 插件。</p>
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> readInputs(PluginContext context) {
        Object raw = context.getInput("inputs", Object.class);
        if (raw instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        return Map.of();
    }

    @Override
    public void destroy() {
        log.info("FlowPlugin 已销毁");
    }

    @Override
    public PluginMetadata getMetadata() {
        return new PluginMetadata() {
            @Override
            public String getPluginId() {
                return PLUGIN_ID;
            }

            @Override
            public String getVersion() {
                return "1.0.0";
            }

            @Override
            public String getName() {
                return "流程引擎插件";
            }

            @Override
            public String getDescription() {
                return "加载流程定义并驱动双录会话的节点流转";
            }
        };
    }

    private PluginResult listDefinitions() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (ProcessDefinition definition : definitionLoader.listDefinitions()) {
            items.add(toSummary(definition));
        }
        Map<String, Object> data = new HashMap<>();
        data.put("total", items.size());
        data.put("items", items);
        return PluginResult.success(data);
    }

    private PluginResult definitionDetail(String processId) {
        if (processId == null || processId.isBlank()) {
            return PluginResult.error(400, "缺少 processId 参数");
        }
        for (ProcessDefinition definition : definitionLoader.listDefinitions()) {
            if (processId.equals(definition.getProcessId())) {
                Map<String, Object> detail = toSummary(definition);
                List<Map<String, Object>> nodes = new ArrayList<>();
                for (ProcessNode node : definition.getNodes()) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("nodeId", node.getNodeId());
                    item.put("name", node.getName());
                    item.put("nodeType", node.getNodeType() != null ? node.getNodeType().name() : null);
                    item.put("plugin", node.getPlugin());
                    item.put("timeout", node.getTimeout());
                    item.put("maxRetries", node.getMaxRetries());
                    item.put("params", node.getParams());
                    nodes.add(item);
                }
                detail.put("nodes", nodes);
                Map<String, Object> data = new HashMap<>();
                data.put("definition", detail);
                return PluginResult.success(data);
            }
        }
        return PluginResult.error(404, "流程定义不存在：" + processId);
    }

    private PluginResult startProcess(String sessionId, String processId,
                                      Map<String, Object> inputs) throws Exception {
        if (sessionId == null || sessionId.isBlank()) {
            return PluginResult.error(400, "缺少 sessionId 参数");
        }
        if (processId == null || processId.isBlank()) {
            return PluginResult.error(400, "缺少 processId 参数");
        }

        Map<String, Object> initialData = new HashMap<>();
        if (inputs != null && !inputs.isEmpty()) {
            initialData.put(NodeExecutor.SESSION_INPUTS_KEY, inputs);
        }
        ProcessInstance instance = processEngine.startProcess(processId, sessionId, initialData);
        flowSessionService.updateState(sessionId, "INITIALIZING", null);

        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("processId", processId);
        data.put("currentNodeId", instance.getCurrentNodeId());
        return PluginResult.success(data);
    }

    private PluginResult processStatus(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return PluginResult.error(400, "缺少 sessionId 参数");
        }
        ProcessInstance instance = processEngine.getInstance(sessionId);
        if (instance == null) {
            return PluginResult.error(404, "会话没有运行中的流程实例：" + sessionId);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("processId", instance.getProcessDefinition().getProcessId());
        data.put("state", instance.getState() != null ? instance.getState().name() : null);
        data.put("currentNodeId", instance.getCurrentNodeId());
        data.put("history", instance.getHistory());
        return PluginResult.success(data);
    }

    private PluginResult advance(String sessionId, Map<String, Object> inputs) {
        if (sessionId == null || sessionId.isBlank()) {
            return PluginResult.error(400, "缺少 sessionId 参数");
        }
        ProcessInstance instance = processEngine.getInstance(sessionId);
        if (instance == null) {
            return PluginResult.error(404, "会话没有运行中的流程实例：" + sessionId);
        }

        // 人工环节（如上传人脸照、音频）再推进时，把新输入并入会话数据
        if (inputs != null && !inputs.isEmpty()) {
            instance.getContext().getSessionData().put(NodeExecutor.SESSION_INPUTS_KEY, inputs);
        }

        String nodeIdBefore = instance.getCurrentNodeId();
        PluginResult nodeResult = processEngine.executeNode(instance);
        String processState = instance.getState() != null ? instance.getState().name() : null;

        // 流程走完时把结果写回会话，避免 flow_session 永远停在 INITIALIZING
        if (instance.getState() == ProcessInstance.ProcessState.COMPLETED) {
            boolean hasFailedNode = instance.getContext().getAllNodeResults().values().stream()
                    .anyMatch(item -> !item.isSuccess());
            // 有节点失败过还能走完，说明是人工复核兜住的，结果单独标记
            flowSessionService.updateState(sessionId, "COMPLETED",
                    hasFailedNode ? "MANUAL_PASS" : "PASS");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("nodeId", nodeIdBefore);
        data.put("currentNodeId", instance.getCurrentNodeId());
        data.put("processState", processState);
        data.put("success", nodeResult.isSuccess());
        data.put("errorMessage", nodeResult.getErrorMessage());
        data.put("nodeResult", nodeResult.getData());
        return PluginResult.success(data);
    }

    private Map<String, Object> toSummary(ProcessDefinition definition) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("processId", definition.getProcessId());
        item.put("name", definition.getName());
        item.put("version", definition.getVersion());
        item.put("description", definition.getDescription());
        item.put("nodeCount", definition.getNodes() != null ? definition.getNodes().size() : 0);
        return item;
    }
}