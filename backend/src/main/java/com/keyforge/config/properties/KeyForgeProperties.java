/**
 * KeyForge 应用配置属性绑定模型。
 */
package com.keyforge.config.properties;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "keyforge")
public record KeyForgeProperties(
        String masterKeyFile,
        String bootstrapAdminUsername,
        String bootstrapAdminPassword,
        Duration sessionTimeout,
        int maxPayloadBytes,
        int maxAadBytes,
        int loginMaxFailures,
        Duration loginLockDuration,
        Db businessDb,
        Db migration,
        List<String> corsOrigins,
        String seedUserUsername,
        String seedUserPassword,
        String seedAuditorUsername,
        String seedAuditorPassword,
        long defaultUserQuota,
        long defaultKeyQuota,
        long defaultKeyQuotaCap,
        int rateLimitCapacity,
        int rateLimitRefillPerSecond) {

    public record Db(String url, String username, String password) {
    }
}
