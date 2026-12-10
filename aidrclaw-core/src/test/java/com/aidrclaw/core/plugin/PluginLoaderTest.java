package com.aidrclaw.core.plugin;

import com.aidrclaw.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 插件加载器测试
 *
 * <p>不启动 Spring 上下文：直接 new PluginLoader()，通过 test classpath 下的
 * META-INF/services 注册（MockPlugin）验证 ServiceLoader 加载逻辑，可在无数据库环境运行。
 */
class PluginLoaderTest {

    private PluginLoader pluginLoader;

    @BeforeEach
    void setUp() {
        pluginLoader = new PluginLoader();
        pluginLoader.loadAllPlugins();
    }

    @Test
    void loadAllPlugins_shouldLoadMockPlugin() {
        pluginLoader.loadAllPlugins();
        
        assertTrue(pluginLoader.getLoadedPluginCount() > 0, "应该至少加载一个插件");
        assertTrue(pluginLoader.isPluginLoaded("mock-plugin"), "应该加载 Mock 插件");
    }

    @Test
    void getPlugin_shouldReturnPlugin() {
        pluginLoader.loadAllPlugins();
        
        Plugin plugin = pluginLoader.getPlugin("mock-plugin");
        assertNotNull(plugin);
        assertEquals("mock-plugin", plugin.getMetadata().getPluginId());
    }

    @Test
    void listPluginIds_shouldContainMockPlugin() {
        pluginLoader.loadAllPlugins();
        
        List<String> pluginIds = pluginLoader.listPluginIds();
        assertTrue(pluginIds.contains("mock-plugin"));
    }
}
