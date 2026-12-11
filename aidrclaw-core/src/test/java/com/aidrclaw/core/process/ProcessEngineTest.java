package com.aidrclaw.core.process;

import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.rule.RuleEngine;
import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginMetadata;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 流程引擎行为测试
 *
 * <p>覆盖三处容易回归的点：
 * <ol>
 *     <li>节点失败自跳转时重试计数要累加，否则会死循环</li>
 *     <li>重试耗尽后要转入人工复核节点</li>
 *     <li>到达 END_NODE 要真正执行，流程实例才会 COMPLETED</li>
 * </ol>
 */
class ProcessEngineTest {

    private ProcessEngine engine;
    private PluginManager pluginManager;

    @BeforeEach
    void setUp() {
        pluginManager = mock(PluginManager.class);
        ProcessDefinitionLoader loader = new ProcessDefinitionLoader();
        engine = new ProcessEngine(loader, pluginManager, new RuleEngine());

        // 人脸插件固定返回失败，用来模拟 AI 服务不可用
        when(pluginManager.getPlugin("face")).thenReturn(Optional.of(failingPlugin("face")));
    }

    @Test
    @DisplayName("节点失败重试耗尽后转入人工复核，不会原地死循环")
    void testRetryExhaustedGoesToManualReview() throws Exception {
        ProcessInstance instance = engine.startProcess("wealth-product-recording", "s-retry", Map.of());

        engine.executeNode(instance);

        assertEquals("manual-review", instance.getCurrentNodeId());
        // 财富流程 identity-verification 的 maxRetries = 3
        assertEquals(3, instance.getRetryCount("identity-verification"));
        assertEquals(ProcessInstance.ProcessState.RUNNING, instance.getState());
    }

    @Test
    @DisplayName("人工复核完成后执行 END_NODE，流程实例变为 COMPLETED")
    void testReachEndNodeCompletesProcess() throws Exception {
        ProcessInstance instance = engine.startProcess("wealth-product-recording", "s-complete", Map.of());

        engine.executeNode(instance);
        assertEquals("manual-review", instance.getCurrentNodeId());

        engine.executeNode(instance);
        assertEquals("complete", instance.getCurrentNodeId());
        assertEquals(ProcessInstance.ProcessState.COMPLETED, instance.getState());
        assertTrue(instance.getHistory().contains("complete"));
    }

    @Test
    @DisplayName("result.success 能作为跳转条件被读取")
    void testTransitionCanReadResultSuccess() throws Exception {
        ProcessInstance instance = engine.startProcess("wealth-product-recording", "s-cond", Map.of());

        // 失败时应进入人工复核，说明 result.success == false 分支生效
        engine.executeNode(instance);

        assertEquals("manual-review", instance.getCurrentNodeId());
    }

    private Plugin failingPlugin(String pluginId) {
        return new Plugin() {
            @Override
            public void init(PluginContext context) {
            }

            @Override
            public PluginResult execute(PluginContext context) {
                return PluginResult.error("AI 服务不可用");
            }

            @Override
            public void destroy() {
            }

            @Override
            public PluginMetadata getMetadata() {
                return new PluginMetadata() {
                    @Override
                    public String getPluginId() {
                        return pluginId;
                    }

                    @Override
                    public String getVersion() {
                        return "1.0.0";
                    }

                    @Override
                    public String getName() {
                        return "失败插件";
                    }

                    @Override
                    public String getDescription() {
                        return "test";
                    }
                };
            }
        };
    }
}