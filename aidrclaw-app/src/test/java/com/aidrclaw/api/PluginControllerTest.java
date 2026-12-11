package com.aidrclaw.api;

import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.service.PluginStateService;
import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginMetadata;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PluginControllerTest {

    private MockMvc mockMvc;
    private PluginManager pluginManager;
    private PluginStateService pluginStateService;

    @BeforeEach
    void setUp() {
        pluginManager = mock(PluginManager.class);
        pluginStateService = new PluginStateService();
        Plugin plugin = fakePlugin("asr", "语音识别插件");

        when(pluginManager.getAllPlugins()).thenReturn(List.of(plugin));
        when(pluginManager.getPlugin("asr")).thenReturn(Optional.of(plugin));
        when(pluginManager.getPlugin("nope")).thenReturn(Optional.empty());

        mockMvc = MockMvcBuilders
                .standaloneSetup(new PluginController(pluginManager, pluginStateService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/plugins 返回已加载插件")
    void testList() throws Exception {
        mockMvc.perform(get("/api/plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].pluginId").value("asr"))
                .andExpect(jsonPath("$.data[0].enabled").value(true));
    }

    @Test
    @DisplayName("PATCH 切换插件启用状态")
    void testToggle() throws Exception {
        mockMvc.perform(patch("/api/plugins/asr/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false))
                .andExpect(jsonPath("$.data.persistent").value(false));

        mockMvc.perform(get("/api/plugins"))
                .andExpect(jsonPath("$.data[0].enabled").value(false));
    }

    @Test
    @DisplayName("插件不存在时返回 400")
    void testToggleUnknownPlugin() throws Exception {
        mockMvc.perform(patch("/api/plugins/nope/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    private Plugin fakePlugin(String id, String name) {
        return new Plugin() {
            @Override
            public void init(PluginContext context) {
            }

            @Override
            public PluginResult execute(PluginContext context) {
                return PluginResult.success();
            }

            @Override
            public void destroy() {
            }

            @Override
            public PluginMetadata getMetadata() {
                return new PluginMetadata() {
                    @Override
                    public String getPluginId() {
                        return id;
                    }

                    @Override
                    public String getVersion() {
                        return "1.0.0";
                    }

                    @Override
                    public String getName() {
                        return name;
                    }

                    @Override
                    public String getDescription() {
                        return "test";
                    }
                };
            }
        };
    }
}