package com.aidrclaw.plugin.storage;

import com.aidrclaw.core.entity.StorageFile;
import com.aidrclaw.core.mapper.StorageFileMapper;
import com.aidrclaw.plugin.PluginContext;
import com.aidrclaw.plugin.PluginMetadata;
import com.aidrclaw.plugin.PluginResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/**
 * 本地存储插件测试
 *
 * <p>不启动 Spring 上下文：Mapper 使用 Mockito 模拟，只验证插件自身的文件落盘与返回值。
 */
class LocalStoragePluginTest {

    private LocalStoragePlugin storagePlugin;

    @BeforeEach
    void setUp() {
        storagePlugin = new LocalStoragePlugin();

        StorageFileMapper mapper = mock(StorageFileMapper.class);
        // 模拟数据库自增主键回填
        doAnswer(invocation -> {
            StorageFile entity = invocation.getArgument(0);
            entity.setId(1L);
            return 1;
        }).when(mapper).insert(any(StorageFile.class));

        ReflectionTestUtils.setField(storagePlugin, "storageFileMapper", mapper);
        storagePlugin.init(new PluginContext(Map.of("base-path", "./test-storage"), Map.of()));
    }

    @Test
    void saveFile_shouldSaveSuccessfully() {
        byte[] testData = "Test file content for storage plugin".getBytes(StandardCharsets.UTF_8);

        PluginContext saveContext = new PluginContext(
            Map.of("base-path", "./test-storage"),
            Map.of(
                "action", "save",
                "data", new ByteArrayInputStream(testData),
                "businessType", "test",
                "businessId", "test-1",
                "mimeType", "text/plain"
            )
        );

        PluginResult result = storagePlugin.execute(saveContext);

        assertTrue(result.isSuccess(), "文件保存应该成功：" + result.getErrorMessage());
        assertNotNull(result.getData("fileId", Long.class));
        assertNotNull(result.getData("fileHash", String.class));
    }

    @Test
    void getMetadata_shouldReturnCorrectInfo() {
        PluginMetadata metadata = storagePlugin.getMetadata();

        assertEquals("local-storage", metadata.getPluginId());
        assertEquals("1.0.0", metadata.getVersion());
        assertEquals("本地存储插件", metadata.getName());
    }
}