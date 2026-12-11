package com.aidrclaw.api;

import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.service.PluginStateService;
import com.aidrclaw.plugin.Plugin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 插件管理接口
 */
@RestController
@RequestMapping("/api/plugins")
public class PluginController {

    private final PluginManager pluginManager;
    private final PluginStateService pluginStateService;

    public PluginController(PluginManager pluginManager, PluginStateService pluginStateService) {
        this.pluginManager = pluginManager;
        this.pluginStateService = pluginStateService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Plugin plugin : pluginManager.getAllPlugins()) {
            String pluginId = plugin.getMetadata().getPluginId();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("pluginId", plugin.getMetadata().getPluginId());
            item.put("name", plugin.getMetadata().getName());
            item.put("version", plugin.getMetadata().getVersion());
            item.put("description", plugin.getMetadata().getDescription());
            item.put("enabled", pluginStateService.isEnabled(pluginId));
            items.add(item);
        }
        return ApiResponse.ok(items);
    }

    @PatchMapping("/{pluginId}/enabled")
    public ApiResponse<Map<String, Object>> toggle(@PathVariable String pluginId,
                                                   @RequestBody Map<String, Object> body) {
        Plugin plugin = pluginManager.getPlugin(pluginId)
                .orElseThrow(() -> new IllegalArgumentException("插件不存在：" + pluginId));

        Object raw = body != null ? body.get("enabled") : null;
        if (!(raw instanceof Boolean)) {
            throw new IllegalArgumentException("缺少 enabled 布尔值");
        }
        boolean enabled = (Boolean) raw;
        pluginStateService.setEnabled(plugin, enabled);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("pluginId", pluginId);
        data.put("enabled", enabled);
        data.put("persistent", true);
        return ApiResponse.ok(data);
    }
}