package com.aidrclaw.core.process;

import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.rule.RuleEngine;
import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 节点入参组装：节点 params + 会话级媒体输入（FileId → byte[]）。
 */
class NodeExecutorTest {

    private PluginManager pluginManager;
    private NodeExecutor executor;

    @BeforeEach
    void setUp() {
        pluginManager = mock(PluginManager.class);
        executor = new NodeExecutor(pluginManager, mock(RuleEngine.class));
    }

    @Test
    @DisplayName("节点 params 会作为插件入参传给 AI 插件")
    void passesNodeParamsToPlugin() {
        Plugin facePlugin = mock(Plugin.class);
        when(facePlugin.execute(any())).thenReturn(PluginResult.success(Map.of("match", true)));
        when(pluginManager.getPlugin("face")).thenReturn(Optional.of(facePlugin));

        ProcessNode node = nodeWithParams(Map.of("action", "compare"));
        ProcessInstance instance = newInstance();

        PluginResult result = executor.executeNode(node, instance);

        ArgumentCaptor<PluginContext> captor = ArgumentCaptor.forClass(PluginContext.class);
        verify(facePlugin).execute(captor.capture());
        assertThat(captor.getValue().getInput()).containsEntry("action", "compare");
        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    @DisplayName("会话输入里的 xxxFileId 会被 storage 插件读成 byte[] 注入")
    void resolvesFileIdInputToBytes() {
        byte[] imageBytes = {1, 2, 3, 4};
        when(pluginManager.executePlugin(eq("local-storage"), any())).thenReturn(
                PluginResult.success(Map.of("data", imageBytes)));

        Plugin facePlugin = mock(Plugin.class);
        when(facePlugin.execute(any())).thenReturn(PluginResult.success(Map.of("match", true)));
        when(pluginManager.getPlugin("face")).thenReturn(Optional.of(facePlugin));

        ProcessInstance instance = newInstance();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put("image1FileId", 11);
        inputs.put("image2FileId", 12);
        instance.getContext().getSessionData().put(NodeExecutor.SESSION_INPUTS_KEY, inputs);

        executor.executeNode(nodeWithParams(Map.of("action", "compare")), instance);

        ArgumentCaptor<PluginContext> captor = ArgumentCaptor.forClass(PluginContext.class);
        verify(facePlugin).execute(captor.capture());
        Map<String, Object> input = captor.getValue().getInput();
        assertThat(input).containsEntry("action", "compare");
        assertThat(input.get("image1")).isEqualTo(imageBytes);
        assertThat(input.get("image2")).isEqualTo(imageBytes);
        assertThat(input).doesNotContainKey("image1FileId");
    }

    @Test
    @DisplayName("文件读不到时不注入该参数，插件仍会被调用（由插件报缺参）")
    void skipsInputWhenStorageFails() {
        when(pluginManager.executePlugin(eq("local-storage"), any()))
                .thenReturn(PluginResult.error(404, "文件不存在"));

        Plugin facePlugin = mock(Plugin.class);
        when(facePlugin.execute(any())).thenReturn(PluginResult.error("缺少 image1 或 image2 参数"));
        when(pluginManager.getPlugin("face")).thenReturn(Optional.of(facePlugin));

        ProcessInstance instance = newInstance();
        instance.getContext().getSessionData().put(NodeExecutor.SESSION_INPUTS_KEY,
                Map.of("image1FileId", 99));

        PluginResult result = executor.executeNode(nodeWithParams(Map.of("action", "compare")), instance);

        ArgumentCaptor<PluginContext> captor = ArgumentCaptor.forClass(PluginContext.class);
        verify(facePlugin).execute(captor.capture());
        assertThat(captor.getValue().getInput()).doesNotContainKey("image1");
        assertThat(result.isSuccess()).isFalse();
    }

    @Test
    @DisplayName("显式映射 {paramName: {fileId: n}} 可注入与文件名不同的参数（如 audioData）")
    void resolvesExplicitFileMapping() {
        byte[] audioBytes = {9, 8, 7};
        when(pluginManager.executePlugin(eq("local-storage"), any())).thenReturn(
                PluginResult.success(Map.of("data", audioBytes)));

        Plugin asrPlugin = mock(Plugin.class);
        when(asrPlugin.execute(any())).thenReturn(PluginResult.success(Map.of("text", "已了解")));
        when(pluginManager.getPlugin("asr")).thenReturn(Optional.of(asrPlugin));

        ProcessInstance instance = newInstance();
        instance.getContext().getSessionData().put(NodeExecutor.SESSION_INPUTS_KEY,
                Map.of("audioData", Map.of("fileId", 21)));

        ProcessNode node = new ProcessNode();
        node.setNodeId("customer-response");
        node.setNodeType(NodeType.AI_NODE);
        node.setPlugin("asr");
        node.setParams(new HashMap<>(Map.of("sampleRate", 16000)));

        executor.executeNode(node, instance);

        ArgumentCaptor<PluginContext> captor = ArgumentCaptor.forClass(PluginContext.class);
        verify(asrPlugin).execute(captor.capture());
        Map<String, Object> input = captor.getValue().getInput();
        assertThat(input.get("audioData")).isEqualTo(audioBytes);
        assertThat(input).containsEntry("sampleRate", 16000);
    }

    @Test
    @DisplayName("节点未配置 plugin 时直接报错，不会调用插件")
    void failsWhenPluginMissing() {
        ProcessNode node = new ProcessNode();
        node.setNodeId("n1");
        node.setNodeType(NodeType.AI_NODE);

        PluginResult result = executor.executeNode(node, newInstance());
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorMessage()).contains("plugin");
    }

    private ProcessNode nodeWithParams(Map<String, Object> params) {
        ProcessNode node = new ProcessNode();
        node.setNodeId("identity-verification");
        node.setNodeType(NodeType.AI_NODE);
        node.setPlugin("face");
        node.setParams(new HashMap<>(params));
        return node;
    }

    private ProcessInstance newInstance() {
        ProcessDefinition definition = new ProcessDefinition();
        definition.setProcessId("test-flow");
        definition.setNodes(List.of(nodeWithParams(Map.of())));
        return new ProcessInstance("session-1", definition);
    }
}
