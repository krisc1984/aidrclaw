package com.aidrclaw.core.plugin;

import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginMetadata;
import com.aidrclaw.plugin.PluginResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 插件加载器
 *
 * <p>加载顺序：
 * <ol>
 *     <li>Spring 容器中的 {@link Plugin} Bean（可享受依赖注入，如 Mapper）</li>
 *     <li>通过 {@link ServiceLoader} 发现的外部插件（打包在 jar 的 META-INF/services 中）</li>
 * </ol>
 * 同一 pluginId 只保留第一次加载的实例。
 */
@Component
public class PluginLoader {

    private static final Logger logger = LoggerFactory.getLogger(PluginLoader.class);

    private final Map<String, Plugin> loadedPlugins = new ConcurrentHashMap<>();
    private final Map<String, PluginMetadata> pluginMetadata = new ConcurrentHashMap<>();

    /**
     * 可选依赖：不在 Spring 容器中运行（如纯单元测试）时为 null
     */
    @Autowired(required = false)
    private ApplicationContext applicationContext;

    /**
     * 使用 ServiceLoader 发现并加载所有可用插件（无外部配置）
     */
    public void loadAllPlugins() {
        loadAllPlugins(Collections.emptyMap());
    }

    /**
     * 加载所有插件，并按插件 ID 注入初始化配置
     *
     * @param pluginConfigs key 为 pluginId，value 为该插件的配置项
     */
    public void loadAllPlugins(Map<String, Map<String, Object>> pluginConfigs) {
        Map<String, Map<String, Object>> configs = pluginConfigs != null ? pluginConfigs : Collections.emptyMap();
        logger.info("开始加载插件...");

        int loadedCount = 0;

        // 1. Spring Bean 形式的插件（拥有依赖注入能力）
        if (applicationContext != null) {
            for (Plugin plugin : applicationContext.getBeansOfType(Plugin.class).values()) {
                if (loadPlugin(plugin, configs.get(pluginIdOf(plugin))) != null) {
                    loadedCount++;
                }
            }
        }

        // 2. ServiceLoader 形式的外部插件
        ServiceLoader<Plugin> serviceLoader = ServiceLoader.load(Plugin.class);
        for (Plugin plugin : serviceLoader) {
            try {
                if (loadPlugin(plugin, configs.get(pluginIdOf(plugin))) != null) {
                    loadedCount++;
                }
            } catch (Exception e) {
                logger.error("加载插件失败：{}", plugin.getClass().getName(), e);
            }
        }

        logger.info("成功加载 {} 个插件，插件列表：{}", loadedCount, loadedPlugins.keySet());
    }

    /**
     * 加载单个插件（无外部配置）
     *
     * @param plugin 插件实例
     * @return 插件 ID，加载失败或已存在返回 null
     */
    public String loadPlugin(Plugin plugin) {
        return loadPlugin(plugin, Collections.emptyMap());
    }

    /**
     * 加载单个插件
     *
     * @param plugin 插件实例
     * @param config 初始化配置，可为 null
     * @return 插件 ID，加载失败或已存在返回 null
     */
    public String loadPlugin(Plugin plugin, Map<String, Object> config) {
        try {
            PluginMetadata metadata = plugin.getMetadata();
            String pluginId = metadata.getPluginId();

            if (loadedPlugins.containsKey(pluginId)) {
                logger.warn("插件 {} 已存在，跳过加载", pluginId);
                return null;
            }

            // PluginContext.getConfig() 返回不可变视图，配置必须在构造时传入
            PluginContext context = new PluginContext(config, null);
            plugin.init(context);

            loadedPlugins.put(pluginId, plugin);
            pluginMetadata.put(pluginId, metadata);

            logger.info("插件加载成功：{} v{}", metadata.getName(), metadata.getVersion());
            return pluginId;

        } catch (Exception e) {
            logger.error("初始化插件失败：{}", plugin.getClass().getName(), e);
            return null;
        }
    }

    private String pluginIdOf(Plugin plugin) {
        try {
            return plugin.getMetadata().getPluginId();
        } catch (Exception e) {
            return plugin.getClass().getName();
        }
    }

    /**
     * 卸载插件
     * 
     * @param pluginId 插件 ID
     */
    public void unloadPlugin(String pluginId) {
        Plugin plugin = loadedPlugins.remove(pluginId);
        if (plugin != null) {
            try {
                plugin.destroy();
                pluginMetadata.remove(pluginId);
                logger.info("插件已卸载：{}", pluginId);
            } catch (Exception e) {
                logger.error("卸载插件失败：{}", pluginId, e);
            }
        }
    }

    /**
     * 获取已加载的插件
     * 
     * @param pluginId 插件 ID
     * @return 插件实例，不存在返回 null
     */
    public Plugin getPlugin(String pluginId) {
        return loadedPlugins.get(pluginId);
    }

    /**
     * 获取所有已加载的插件
     * 
     * @return 插件列表
     */
    public List<Plugin> getAllPlugins() {
        return new ArrayList<>(loadedPlugins.values());
    }

    /**
     * 获取所有插件元数据
     * 
     * @return 元数据列表
     */
    public List<PluginMetadata> getAllPluginMetadata() {
        return new ArrayList<>(pluginMetadata.values());
    }

    /**
     * 检查插件是否已加载
     * 
     * @param pluginId 插件 ID
     * @return true 如果已加载
     */
    public boolean isPluginLoaded(String pluginId) {
        return loadedPlugins.containsKey(pluginId);
    }

    /**
     * 获取已加载插件数量
     * 
     * @return 插件数量
     */
    public int getLoadedPluginCount() {
        return loadedPlugins.size();
    }

    /**
     * 获取插件元数据
     * 
     * @param pluginId 插件 ID
     * @return 元数据，不存在返回 null
     */
    public PluginMetadata getPluginMetadata(String pluginId) {
        return pluginMetadata.get(pluginId);
    }

    /**
     * 列出所有已加载插件的 ID
     * 
     * @return 插件 ID 列表
     */
    public List<String> listPluginIds() {
        return new ArrayList<>(loadedPlugins.keySet());
    }
}
