package com.keyforge.config;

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
        boolean rateLimitEnabled,
        int rateLimitRps,
        int rateLimitBurst,
        int auditBatchSize,
        int auditFlushMs,
        int auditQueueCapacity,
        int auditAckTimeoutMs,
        Db businessDb,
        Db auditDb,
        Db migration,
        Db auditMigration,
        List<String> corsOrigins) {

    public record Db(String url, String username, String password) {
    }
}
