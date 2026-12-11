package com.aidrclaw.core.service;

import com.aidrclaw.plugin.Plugin;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 插件启用状态（运行态开关）
 *
 * <p>当前只保存在内存里，重启后回到「全部启用」。
 * 真正的启停持久化需要补 plugin_instance 表的写入，属于后续迭代。
 */
@Service
public class PluginStateService {

    private final Set<String> disabled = ConcurrentHashMap.newKeySet();

    public boolean isEnabled(Plugin plugin) {
        return !disabled.contains(plugin.getMetadata().getPluginId());
    }

    public void setEnabled(String pluginId, boolean enabled) {
        if (enabled) {
            disabled.remove(pluginId);
        } else {
            disabled.add(pluginId);
        }
    }

    public Set<String> getDisabledPluginIds() {
        return Set.copyOf(disabled);
    }
}