package com.aidrclaw.core.process;

import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginResult;
import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.rule.RuleEngine;
import com.aidrclaw.core.rule.RuleScriptContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 节点执行器
 * 
 * 根据节点类型执行不同的逻辑：
 * - AI_NODE: 调用插件执行
 * - AGENT_NODE: 执行脚本（预留）
 * - MANUAL_NODE: 等待人工操作
 * - END_NODE: 标记结束
 * 
 * @author aidrclaw
 * @since 1.0.0
 */
public class NodeExecutor {
    
    private static final Logger logger = LoggerFactory.getLogger(NodeExecutor.class);

    /** 会话级输入在 sessionData 里的键名 */
    public static final String SESSION_INPUTS_KEY = "inputs";
    /** 以该后缀结尾的输入会被当作 storage 文件 ID，读成 byte[] 注入 */
    public static final String FILE_ID_SUFFIX = "FileId";
    /** 读取媒体文件用的存储插件 */
    private static final String STORAGE_PLUGIN_ID = "local-storage";
    
    private final PluginManager pluginManager;
    private final RuleEngine ruleEngine;
    
    public NodeExecutor(PluginManager pluginManager, RuleEngine ruleEngine) {
        this.pluginManager = pluginManager;
        this.ruleEngine = ruleEngine;
    }
    
    /**
     * 执行节点
     * 
     * @param node 流程节点
     * @param instance 流程实例
     * @return 执行结果
     */
    public PluginResult executeNode(ProcessNode node, ProcessInstance instance) {
        logger.info("Executing node: {} ({})", node.getNodeId(), node.getNodeType());
        
        return switch (node.getNodeType()) {
            case AI_NODE -> executeAiNode(node, instance);
            case AGENT_NODE -> executeAgentNode(node, instance);
            case MANUAL_NODE -> executeManualNode(node, instance);
            case END_NODE -> executeEndNode(node, instance);
            case CONDITION_NODE -> executeConditionNode(node, instance);
        };
    }
    
    /**
     * 执行 AI 节点
     */
    private PluginResult executeAiNode(ProcessNode node, ProcessInstance instance) {
        String pluginId = node.getPlugin();
        if (pluginId == null) {
            return PluginResult.error("AI_NODE must have a plugin configured");
        }

        Map<String, Object> input;
        try {
            input = buildNodeInput(node, instance);
        } catch (Exception e) {
            logger.error("构建节点 {} 入参失败：{}", node.getNodeId(), e.getMessage());
            return PluginResult.error("构建节点入参失败：" + e.getMessage());
        }

        // PluginContext 的 config/input 为不可变视图，必须在构造时注入会话数据
        PluginContext pluginContext = new PluginContext(
                instance.getContext().getSessionData(), input);

        try {
            Plugin plugin = pluginManager.getPlugin(pluginId).orElse(null);
            if (plugin == null) {
                return PluginResult.error("Plugin not found: " + pluginId);
            }

            // 插件由 PluginLoader 统一初始化和持有生命周期，
            // 节点执行不再 init/destroy，否则会把共享实例（如 MinIO 客户端）销毁
            PluginResult result = plugin.execute(pluginContext);

            // 保存结果到上下文
            instance.getContext().setNodeResult(node.getNodeId(), result);

            return result;
        } catch (Exception e) {
            logger.error("Failed to execute AI node {}: {}", node.getNodeId(), e.getMessage());
            return PluginResult.error("Plugin execution failed: " + e.getMessage());
        }
    }

    /**
     * 组装插件入参：节点固定 params + 会话级媒体输入。
     *
     * <p>会话输入支持两种媒体写法，最终都会变成 {@code byte[]}：
     * <ul>
     *     <li>简写 {@code image1FileId: 12} → 注入 {@code image1}（去掉 FileId 后缀）</li>
     *     <li>显式 {@code audioData: {fileId: 12}} → 注入 {@code audioData}
     *         （用于插件参数名与文件名不一致的情况，如 asr 要的是 audioData）</li>
     * </ul>
     * 其余键原样透传。</p>
     */
    private Map<String, Object> buildNodeInput(ProcessNode node, ProcessInstance instance) {
        Map<String, Object> input = new LinkedHashMap<>();
        if (node.getParams() != null) {
            input.putAll(node.getParams());
        }

        Object rawInputs = instance.getContext().getSessionData().get(SESSION_INPUTS_KEY);
        if (!(rawInputs instanceof Map<?, ?> sessionInputs)) {
            return input;
        }

        for (Map.Entry<?, ?> entry : sessionInputs.entrySet()) {
            String key = String.valueOf(entry.getKey());
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            if (key.endsWith(FILE_ID_SUFFIX)) {
                String paramName = key.substring(0, key.length() - FILE_ID_SUFFIX.length());
                byte[] data = loadFileBytes(toLong(value));
                if (data != null) {
                    input.put(paramName, data);
                }
            } else if (value instanceof Map<?, ?> mapping && mapping.get("fileId") != null) {
                byte[] data = loadFileBytes(toLong(mapping.get("fileId")));
                if (data != null) {
                    input.put(key, data);
                }
            } else {
                input.put(key, value);
            }
        }
        return input;
    }

    private byte[] loadFileBytes(Long fileId) {
        PluginResult loaded = pluginManager.executePlugin(STORAGE_PLUGIN_ID, Map.of(
                "action", "load",
                "fileId", fileId));
        if (!loaded.isSuccess()) {
            logger.warn("读取文件 {} 失败：{}", fileId, loaded.getErrorMessage());
            return null;
        }
        return loaded.getData("data", byte[].class);
    }

    private Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
    
    /**
     * 执行 Agent 节点（预留实现）
     */
    private PluginResult executeAgentNode(ProcessNode node, ProcessInstance instance) {
        logger.info("Agent node execution (placeholder): {}", node.getNodeId());
        // Phase 6 实现完整的 Agent 对话逻辑
        return PluginResult.success();
    }
    
    /**
     * 执行人工节点
     */
    private PluginResult executeManualNode(ProcessNode node, ProcessInstance instance) {
        logger.info("Manual node execution: {}", node.getNodeId());
        // 暂停流程，等待人工操作
        instance.setState(ProcessInstance.ProcessState.PAUSED);
        return PluginResult.success();
    }
    
    /**
     * 执行结束节点
     */
    private PluginResult executeEndNode(ProcessNode node, ProcessInstance instance) {
        logger.info("Process completed for session: {}", instance.getSessionId());
        instance.setState(ProcessInstance.ProcessState.COMPLETED);
        instance.markNodeCompleted(node.getNodeId());
        return PluginResult.success();
    }
    
    /**
     * 执行条件节点
     */
    private PluginResult executeConditionNode(ProcessNode node, ProcessInstance instance) {
        logger.info("Condition node evaluation: {}", node.getNodeId());
        // 条件节点本身不执行操作，只是评估条件
        return PluginResult.success();
    }
}
