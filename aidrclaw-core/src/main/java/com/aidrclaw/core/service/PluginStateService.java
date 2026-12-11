package com.aidrclaw.core.service;

import com.aidrclaw.core.entity.PluginInstance;
import com.aidrclaw.core.mapper.PluginInstanceMapper;
import com.aidrclaw.plugin.Plugin;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 插件启用状态
 *
 * <p>状态持久化在 {@code plugin_instance} 表：{@code ACTIVE} 表示启用，
 * {@code DISABLED} 表示人工停用。数据库无记录时视为启用（默认全开）。
 * 停用只影响业务编排层的可用性，不会卸载已初始化的插件实例。
 */
@Slf4j
@Service
public class PluginStateService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DISABLED = "DISABLED";

    private final PluginInstanceMapper pluginInstanceMapper;

    public PluginStateService(PluginInstanceMapper pluginInstanceMapper) {
        this.pluginInstanceMapper = pluginInstanceMapper;
    }

    public boolean isEnabled(String pluginId) {
        PluginInstance instance = pluginInstanceMapper.selectByPluginId(pluginId);
        return instance == null || !STATUS_DISABLED.equalsIgnoreCase(instance.getStatus());
    }

    public boolean isEnabled(Plugin plugin) {
        return isEnabled(plugin.getMetadata().getPluginId());
    }

    /**
     * 设置启用状态；记录不存在时先登记再更新。
     */
    @Transactional
    public void setEnabled(Plugin plugin, boolean enabled) {
        String pluginId = plugin.getMetadata().getPluginId();
        PluginInstance instance = pluginInstanceMapper.selectByPluginId(pluginId);
        String status = enabled ? STATUS_ACTIVE : STATUS_DISABLED;

        if (instance == null) {
            PluginInstance created = new PluginInstance();
            created.setPluginId(pluginId);
            created.setPluginName(plugin.getMetadata().getName());
            created.setVersion(plugin.getMetadata().getVersion());
            created.setStatus(status);
            created.setLoadedAt(LocalDateTime.now());
            created.setCreatedAt(LocalDateTime.now());
            created.setUpdatedAt(LocalDateTime.now());
            pluginInstanceMapper.insert(created);
        } else {
            instance.setStatus(status);
            instance.setUpdatedAt(LocalDateTime.now());
            pluginInstanceMapper.update(instance);
        }
        log.info("插件 {} 状态更新为 {}", pluginId, status);
    }

    /**
     * 登记已加载的插件（启动时调用）；已存在时保留人工设置的停用状态。
     */
    @Transactional
    public void registerLoaded(Plugin plugin) {
        String pluginId = plugin.getMetadata().getPluginId();
        PluginInstance instance = pluginInstanceMapper.selectByPluginId(pluginId);

        if (instance == null) {
            PluginInstance created = new PluginInstance();
            created.setPluginId(pluginId);
            created.setPluginName(plugin.getMetadata().getName());
            created.setVersion(plugin.getMetadata().getVersion());
            created.setStatus(STATUS_ACTIVE);
            created.setLoadedAt(LocalDateTime.now());
            created.setCreatedAt(LocalDateTime.now());
            created.setUpdatedAt(LocalDateTime.now());
            pluginInstanceMapper.insert(created);
        } else {
            instance.setPluginName(plugin.getMetadata().getName());
            instance.setVersion(plugin.getMetadata().getVersion());
            instance.setLoadedAt(LocalDateTime.now());
            instance.setUpdatedAt(LocalDateTime.now());
            pluginInstanceMapper.update(instance);
        }
    }

    public List<PluginInstance> listRecords() {
        return pluginInstanceMapper.selectAll();
    }
}