package com.aidrclaw.core.plugin;

import com.aidrclaw.core.config.PluginProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 插件加载器 - 应用启动时自动加载所有插件
 *
 * <p>插件的初始化配置取自 application.yml 的 {@code plugins.<pluginId>} 节点，
 * 单个插件初始化失败只记录日志，不影响应用启动。
 */
@Component
public class PluginLoaderRunner implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(PluginLoaderRunner.class);

    private final PluginLoader pluginLoader;
    private final PluginProperties pluginProperties;

    public PluginLoaderRunner(PluginLoader pluginLoader, PluginProperties pluginProperties) {
        this.pluginLoader = pluginLoader;
        this.pluginProperties = pluginProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        logger.info("正在加载插件...");
        try {
            pluginLoader.loadAllPlugins(pluginProperties);
        } catch (Exception e) {
            logger.error("插件加载过程异常，系统将以降级方式启动", e);
        }
        logger.info("插件加载完成，共加载 {} 个插件：{}",
                pluginLoader.getLoadedPluginCount(), pluginLoader.listPluginIds());
    }
}