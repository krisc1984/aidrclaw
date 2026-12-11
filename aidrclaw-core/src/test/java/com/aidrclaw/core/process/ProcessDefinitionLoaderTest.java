package com.aidrclaw.core.process;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 流程定义 YAML 的结构约束：ASR 节点必须带 sampleRate 参数，否则线上会静默用默认值。
 */
class ProcessDefinitionLoaderTest {

    private final ProcessDefinitionLoader loader = new ProcessDefinitionLoader();

    @Test
    @DisplayName("基金流程包含客户应答节点，且声明 asr 插件与采样率参数")
    void fundProcessHasAsrNode() throws Exception {
        ProcessDefinition definition = loader.loadFromClasspath("fund-product-recording");

        ProcessNode node = definition.getNodes().stream()
                .filter(item -> "customer-response".equals(item.getNodeId()))
                .findFirst()
                .orElse(null);

        assertThat(node).isNotNull();
        assertThat(node.getNodeType()).isEqualTo(NodeType.AI_NODE);
        assertThat(node.getPlugin()).isEqualTo("asr");
        assertThat(node.getParams()).containsEntry("sampleRate", 16000);
        assertThat(node.getTransitions()).isNotEmpty();
    }

    @Test
    @DisplayName("理财流程同样具备客户应答节点")
    void wealthProcessHasAsrNode() throws Exception {
        ProcessDefinition definition = loader.loadFromClasspath("wealth-product-recording");

        ProcessNode node = definition.getNodes().stream()
                .filter(item -> "customer-response".equals(item.getNodeId()))
                .findFirst()
                .orElse(null);

        assertThat(node).isNotNull();
        assertThat(node.getPlugin()).isEqualTo("asr");
    }

    @Test
    @DisplayName("身份核验节点声明 face 插件的 compare 动作")
    void identityNodeDeclaresCompareAction() throws Exception {
        ProcessDefinition definition = loader.loadFromClasspath("fund-product-recording");

        Map<String, Object> params = definition.getNodes().stream()
                .filter(item -> "identity-verification".equals(item.getNodeId()))
                .findFirst()
                .map(ProcessNode::getParams)
                .orElseThrow();

        assertThat(params).containsEntry("action", "compare");
    }
}
