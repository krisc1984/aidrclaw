package com.aidrclaw.api;

import com.aidrclaw.core.entity.PluginInstance;
import com.aidrclaw.core.mapper.PluginInstanceMapper;
import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.service.PluginStateService;
import com.aidrclaw.plugin.Plugin;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginMetadata;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PluginControllerTest {

    private MockMvc mockMvc;
    private PluginInstanceMapper pluginInstanceMapper;

    @BeforeEach
    void setUp() {
        PluginManager pluginManager = mock(PluginManager.class);
        pluginInstanceMapper = mock(PluginInstanceMapper.class);
        PluginStateService pluginStateService = new PluginStateService(pluginInstanceMapper);
        Plugin plugin = fakePlugin("asr", "语音识别插件");

        when(pluginManager.getAllPlugins()).thenReturn(List.of(plugin));
        when(pluginManager.getPlugin("asr")).thenReturn(Optional.of(plugin));
        when(pluginManager.getPlugin("nope")).thenReturn(Optional.empty());
        // 默认无记录 = 启用
        when(pluginInstanceMapper.selectByPluginId("asr")).thenReturn(null);

        mockMvc = MockMvcBuilders
                .standaloneSetup(new PluginController(pluginManager, pluginStateService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/plugins 返回已加载插件，无记录时视为启用")
    void testList() throws Exception {
        mockMvc.perform(get("/api/plugins"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].pluginId").value("asr"))
                .andExpect(jsonPath("$.data[0].enabled").value(true));
    }

    @Test
    @DisplayName("PATCH 停用插件时写入 plugin_instance")
    void testDisablePersists() throws Exception {
        mockMvc.perform(patch("/api/plugins/asr/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false))
                .andExpect(jsonPath("$.data.persistent").value(true));

        ArgumentCaptor<PluginInstance> captor = ArgumentCaptor.forClass(PluginInstance.class);
        verify(pluginInstanceMapper).insert(captor.capture());
        assertEquals("asr", captor.getValue().getPluginId());
        assertEquals(PluginStateService.STATUS_DISABLED, captor.getValue().getStatus());
    }

    @Test
    @DisplayName("DB 中为 DISABLED 时列表显示为停用")
    void testDisabledFromDatabase() throws Exception {
        PluginInstance record = new PluginInstance();
        record.setPluginId("asr");
        record.setStatus(PluginStateService.STATUS_DISABLED);
        when(pluginInstanceMapper.selectByPluginId("asr")).thenReturn(record);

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