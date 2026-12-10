package com.aidrclaw.ai;

import com.aidrclaw.core.plugin.PluginLoader;
import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginMetadata;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AI 插件集成测试
 *
 * <p>不启动 Spring 上下文：直接通过 ServiceLoader 验证 AI 插件是否被正确注册和加载，
 * 因此可以在没有数据库、没有 AI 服务的环境下运行。
 */
class AiIntegrationTest {

    private PluginLoader pluginLoader;
    private PluginContext asrContext;
    private PluginContext faceContext;
    private PluginContext ttsContext;

    @BeforeEach
    void setUp() {
        pluginLoader = new PluginLoader();
        pluginLoader.loadAllPlugins();

        // PluginContext 对外暴露的 config/input 是不可变视图，必须在构造时传入
        asrContext = new PluginContext(Map.of("asr.service.url", "http://localhost:8000"), Map.of());
        faceContext = new PluginContext(Map.of("face.service.url", "http://localhost:8001"), Map.of());
        ttsContext = new PluginContext(Map.of("tts.service.url", "http://localhost:8002"), Map.of());
    }

    @Test
    @DisplayName("三个 AI 插件通过 ServiceLoader 被自动注册并加载")
    void testPluginLoading() {
        assertTrue(pluginLoader.isPluginLoaded("asr"), "ASR 插件应该已加载，检查 META-INF/services 注册");
        assertTrue(pluginLoader.isPluginLoaded("face"), "Face 插件应该已加载，检查 META-INF/services 注册");
        assertTrue(pluginLoader.isPluginLoaded("tts"), "TTS 插件应该已加载，检查 META-INF/services 注册");
        assertTrue(pluginLoader.getLoadedPluginCount() >= 3, "应该至少加载 3 个 AI 插件");
    }

    @Test
    void testAsrPluginInitialization() {
        Plugin asrPlugin = pluginLoader.getPlugin("asr");
        assertNotNull(asrPlugin, "ASR 插件不应为 null");
        asrPlugin.init(asrContext);

        PluginMetadata metadata = asrPlugin.getMetadata();
        assertEquals("asr", metadata.getPluginId());
        assertEquals("1.0.0", metadata.getVersion());
        assertNotNull(metadata.getName());
        assertNotNull(metadata.getDescription());
    }

    @Test
    void testFacePluginInitialization() {
        Plugin facePlugin = pluginLoader.getPlugin("face");
        assertNotNull(facePlugin, "Face 插件不应为 null");
        facePlugin.init(faceContext);

        PluginMetadata metadata = facePlugin.getMetadata();
        assertEquals("face", metadata.getPluginId());
        assertEquals("1.0.0", metadata.getVersion());
        assertNotNull(metadata.getName());
        assertNotNull(metadata.getDescription());
    }

    @Test
    void testTtsPluginInitialization() {
        Plugin ttsPlugin = pluginLoader.getPlugin("tts");
        assertNotNull(ttsPlugin, "TTS 插件不应为 null");
        ttsPlugin.init(ttsContext);

        PluginMetadata metadata = ttsPlugin.getMetadata();
        assertEquals("tts", metadata.getPluginId());
        assertEquals("1.0.0", metadata.getVersion());
        assertNotNull(metadata.getName());
        assertNotNull(metadata.getDescription());
    }

    @Test
    void testAsrPluginExecuteWithMissingAudio() {
        Plugin asrPlugin = pluginLoader.getPlugin("asr");
        assertNotNull(asrPlugin);

        PluginResult result = asrPlugin.execute(new PluginContext());
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("audioData"));
    }

    @Test
    void testFacePluginExecuteWithMissingAction() {
        Plugin facePlugin = pluginLoader.getPlugin("face");
        assertNotNull(facePlugin);

        PluginResult result = facePlugin.execute(new PluginContext());
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("action"));
    }

    @Test
    void testFacePluginExecuteWithUnknownAction() {
        Plugin facePlugin = pluginLoader.getPlugin("face");
        assertNotNull(facePlugin);
        facePlugin.init(faceContext);

        PluginContext context = new PluginContext(Map.of(), Map.of("action", "unknown_action"));

        PluginResult result = facePlugin.execute(context);
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("未知操作"));
    }

    @Test
    void testTtsPluginExecuteWithMissingText() {
        Plugin ttsPlugin = pluginLoader.getPlugin("tts");
        assertNotNull(ttsPlugin);

        PluginResult result = ttsPlugin.execute(new PluginContext());
        assertFalse(result.isSuccess());
        assertTrue(result.getErrorMessage().contains("text"));
    }

    @Test
    void testAllPluginsDestroy() {
        Plugin asrPlugin = pluginLoader.getPlugin("asr");
        Plugin facePlugin = pluginLoader.getPlugin("face");
        Plugin ttsPlugin = pluginLoader.getPlugin("tts");

        // destroy 方法内部只打日志，不应抛出异常
        asrPlugin.destroy();
        facePlugin.destroy();
        ttsPlugin.destroy();
    }

    @Test
    void testPluginMetadataConsistency() {
        Plugin asrPlugin = pluginLoader.getPlugin("asr");
        Plugin facePlugin = pluginLoader.getPlugin("face");
        Plugin ttsPlugin = pluginLoader.getPlugin("tts");

        String asrId = asrPlugin.getMetadata().getPluginId();
        String faceId = facePlugin.getMetadata().getPluginId();
        String ttsId = ttsPlugin.getMetadata().getPluginId();

        assertNotEquals(asrId, faceId, "ASR 和 Face 插件 ID 不应相同");
        assertNotEquals(asrId, ttsId, "ASR 和 TTS 插件 ID 不应相同");
        assertNotEquals(faceId, ttsId, "Face 和 TTS 插件 ID 不应相同");

        assertTrue(asrPlugin.getMetadata().getVersion().matches("\\d+\\.\\d+\\.\\d+"), "ASR 版本号格式应该正确");
        assertTrue(facePlugin.getMetadata().getVersion().matches("\\d+\\.\\d+\\.\\d+"), "Face 版本号格式应该正确");
        assertTrue(ttsPlugin.getMetadata().getVersion().matches("\\d+\\.\\d+\\.\\d+"), "TTS 版本号格式应该正确");
    }
}