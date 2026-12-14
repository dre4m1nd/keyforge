package com.keyforge.keymgmt;

import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KeyMetaCache {

    private static final Duration TTL = Duration.ofSeconds(60);

    private final StringRedisTemplate redisTemplate;

    public KeyMetaCache(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public KeyRow get(UUID keyId) {
        String json = redisTemplate.opsForValue().get(key(keyId));
        if (json == null) {
            return null;
        }
        try {
            return JsonMapper.shared().readValue(json, KeyRow.class);
        } catch (RuntimeException e) {
            redisTemplate.delete(key(keyId));
            return null;
        }
    }

    public void put(KeyRow row) {
        try {
            redisTemplate.opsForValue().set(key(row.getId()), JsonMapper.shared().writeValueAsString(row), TTL);
        } catch (RuntimeException ignored) {
            // Cache is advisory; the database remains authoritative.
        }
    }

    public void evictAfterCommit(UUID keyId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict(keyId);
                }
            });
        } else {
            evict(keyId);
        }
    }

    public void evict(UUID keyId) {
        redisTemplate.delete(key(keyId));
    }

    private static String key(UUID keyId) {
        return "kf:key:" + keyId;
    }
}
