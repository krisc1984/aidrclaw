package com.aidrclaw.plugin.flow;

import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.process.ProcessDefinitionLoader;
import com.aidrclaw.core.process.ProcessEngine;
import com.aidrclaw.core.rule.RuleEngine;
import com.aidrclaw.core.service.FlowSessionService;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class FlowPluginTest {

    private FlowPlugin plugin;

    @BeforeEach
    void setUp() {
        ProcessDefinitionLoader loader = new ProcessDefinitionLoader();
        ProcessEngine engine = new ProcessEngine(loader, mock(PluginManager.class), new RuleEngine());
        plugin = new FlowPlugin(loader, engine, mock(FlowSessionService.class));
    }

    @Test
    @DisplayName("插件元数据固定为 flow-engine")
    void testMetadata() {
        assertEquals("flow-engine", plugin.getMetadata().getPluginId());
        assertEquals("流程引擎插件", plugin.getMetadata().getName());
    }

    @Test
    @DisplayName("默认 action 为 list，能列出 classpath 中的流程定义")
    @SuppressWarnings("unchecked")
    void testListDefinitions() {
        PluginResult result = plugin.execute(new PluginContext());

        assertTrue(result.isSuccess());
        List<Map<String, Object>> items = (List<Map<String, Object>>) result.getData().get("items");
        assertNotNull(items);
        assertFalse(items.isEmpty(), "classpath:processes 下应至少有一个流程定义");
        assertEquals(items.size(), result.getData().get("total"));
        assertTrue(items.stream().anyMatch(item -> "fund-product-recording".equals(item.get("processId"))));
    }

    @Test
    @DisplayName("detail 返回节点列表，未知流程返回 404")
    @SuppressWarnings("unchecked")
    void testDefinitionDetail() {
        PluginResult found = plugin.execute(new PluginContext(
                null, Map.of("action", "detail", "processId", "fund-product-recording")));
        assertTrue(found.isSuccess());
        Map<String, Object> definition = (Map<String, Object>) found.getData().get("definition");
        assertNotNull(definition.get("nodes"));

        PluginResult missing = plugin.execute(new PluginContext(
                null, Map.of("action", "detail", "processId", "not-exists")));
        assertFalse(missing.isSuccess());
        assertEquals(404, missing.getStatusCode());
    }

    @Test
    @DisplayName("status 在无运行实例时返回 404")
    void testStatusWithoutInstance() {
        PluginResult result = plugin.execute(new PluginContext(
                null, Map.of("action", "status", "sessionId", "s-404")));

        assertFalse(result.isSuccess());
        assertEquals(404, result.getStatusCode());
    }

    @Test
    @DisplayName("不支持的 action 返回 400")
    void testUnknownAction() {
        PluginResult result = plugin.execute(new PluginContext(
                null, Map.of("action", "explode")));

        assertFalse(result.isSuccess());
        assertEquals(400, result.getStatusCode());
    }
}