package com.aidrclaw.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 插件初始化配置
 *
 * <p>对应 application.yml 中的 {@code plugins} 节点，key 为插件 ID，
 * value 为该插件的配置项集合，启动时由 {@code PluginLoaderRunner} 注入到 PluginContext。
 *
 * <pre>
 * plugins:
 *   minio-storage:
 *     endpoint: http://localhost:9000
 *     access-key: minioadmin
 * </pre>
 */
@Component
@ConfigurationProperties(prefix = "plugins")
public class PluginProperties extends LinkedHashMap<String, Map<String, Object>> {

    /**
     * 获取指定插件的配置，不存在时返回空 Map
     */
    public Map<String, Object> of(String pluginId) {
        Map<String, Object> config = get(pluginId);
        return config != null ? config : Map.of();
    }
}