package com.aidrclaw.api;

import com.aidrclaw.core.process.ProcessDefinition;
import com.aidrclaw.core.process.ProcessDefinitionLoader;
import com.aidrclaw.core.process.ProcessNode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流程定义接口：供管理后台流程设计器读取真实的 classpath 流程配置
 */
@RestController
@RequestMapping("/api/flows")
public class FlowController {

    private final ProcessDefinitionLoader definitionLoader;

    public FlowController(ProcessDefinitionLoader definitionLoader) {
        this.definitionLoader = definitionLoader;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (ProcessDefinition definition : definitionLoader.listDefinitions()) {
            items.add(toSummary(definition));
        }
        return ApiResponse.ok(items);
    }

    @GetMapping("/{processId}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable String processId) {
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
                    nodes.add(item);
                }
                detail.put("nodes", nodes);
                return ApiResponse.ok(detail);
            }
        }
        throw new IllegalArgumentException("流程定义不存在：" + processId);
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