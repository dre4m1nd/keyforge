/**
 * 限流拒绝异常，携带客户端应等待的重试秒数。
 */
package com.keyforge.common;

import com.keyforge.common.Denial;
import com.keyforge.common.DeniedException;
import com.keyforge.common.ErrorCode;

public class RateLimitException extends DeniedException {

    private final long retryAfterSeconds;

    public RateLimitException(long retryAfterSeconds, Denial denial) {
        super(ErrorCode.RATE_LIMITED, "too many requests; retry after " + retryAfterSeconds + "s", denial);
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
