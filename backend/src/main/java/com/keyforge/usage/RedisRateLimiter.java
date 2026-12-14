package com.keyforge.usage;

import com.keyforge.config.KeyForgeProperties;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class RedisRateLimiter {

    public record Decision(boolean allowed, long retryAfterSeconds, long remaining) {
    }

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<List> script;
    private final boolean enabled;
    private final int rps;
    private final int burst;

    public RedisRateLimiter(StringRedisTemplate redisTemplate, KeyForgeProperties properties) {
        this.redisTemplate = redisTemplate;
        this.enabled = properties.rateLimitEnabled();
        this.rps = Math.max(1, properties.rateLimitRps());
        this.burst = Math.max(1, properties.rateLimitBurst());
        DefaultRedisScript<List> loaded = new DefaultRedisScript<>();
        loaded.setLocation(new ClassPathResource("redis/token_bucket.lua"));
        loaded.setResultType(List.class);
        this.script = loaded;
    }

    public Decision acquire(String userId, String keyId, String operationClass) {
        if (!enabled) {
            return new Decision(true, 0, burst);
        }
        String bucket = "kf:rl:" + userId + ":" + keyId + ":" + operationClass;
        double now = System.currentTimeMillis() / 1000.0;
        List<?> result = redisTemplate.execute(script, List.of(bucket),
                Integer.toString(rps), Integer.toString(burst), Double.toString(now), "1");
        if (result == null || result.size() < 3) {
            return new Decision(false, 1, 0);
        }
        boolean allowed = number(result.get(0)) == 1;
        long retry = number(result.get(1));
        long remaining = number(result.get(2));
        return new Decision(allowed, retry, remaining);
    }

    private static long number(Object value) {
        return value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value));
    }
}
