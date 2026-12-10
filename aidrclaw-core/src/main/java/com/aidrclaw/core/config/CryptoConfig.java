package com.aidrclaw.core.config;

import com.aidrclaw.core.crypto.EncryptionKeyStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 加密密钥库配置
 *
 * <p>Keystore 文件路径与口令通过 {@code encryption.keystore.*} 配置，
 * 未配置时使用 {@code ./data/keystore/aidrclaw.jceks} + 默认口令（仅适合本地开发）。
 */
@Slf4j
@Configuration
public class CryptoConfig {

    @Bean
    public EncryptionKeyStore encryptionKeyStore(
            @Value("${encryption.keystore.path:./data/keystore/aidrclaw.jceks}") String keystorePath,
            @Value("${encryption.keystore.password:aidrclaw-dev}") String keystorePassword) {

        java.io.File file = new java.io.File(keystorePath);
        java.io.File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            log.warn("无法创建 keystore 目录：{}", parent.getAbsolutePath());
        }

        EncryptionKeyStore keyStore = new EncryptionKeyStore();
        keyStore.initialize(keystorePath, keystorePassword.toCharArray());
        log.info("EncryptionKeyStore 初始化完成：{}", keystorePath);
        return keyStore;
    }
}