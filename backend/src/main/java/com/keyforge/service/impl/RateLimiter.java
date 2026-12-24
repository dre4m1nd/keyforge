/**
 * 进程内令牌桶限流组件。
 */
package com.keyforge.service.impl;

import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.keyforge.config.properties.KeyForgeProperties;

@Component
public class RateLimiter {

    private record TokenBucket(double tokens, long lastRefillNanos) {
    }

    private final ConcurrentHashMap<String, TokenBucket> buckets = new ConcurrentHashMap<>();
    private final double capacity;
    private final double refillPerSecond;

    public RateLimiter(KeyForgeProperties properties) {
        this.capacity = Math.max(1, properties.rateLimitCapacity());
        this.refillPerSecond = Math.max(0.1, properties.rateLimitRefillPerSecond());
    }

    /**
     * @return 0 when allowed, otherwise the number of seconds to wait before
     *         retrying
     */
    public long acquireToken(String bucketKey) {
        long now = System.nanoTime();
        long[] retryAfter = { 0 };
        buckets.compute(bucketKey, (key, current) -> {
            double tokens = current == null
                    ? capacity
                    : Math.min(capacity, current.tokens()
                            + (now - current.lastRefillNanos()) / 1_000_000_000.0 * refillPerSecond);
            if (tokens >= 1) {
                return new TokenBucket(tokens - 1, now);
            }
            retryAfter[0] = (long) Math.ceil((1 - tokens) / refillPerSecond);
            return new TokenBucket(tokens, now);
        });
        return retryAfter[0];
    }
}
