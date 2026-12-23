/**
 * 当前请求的 requestId 与客户端 IP 上下文。
 */
package com.keyforge.common;

import java.util.UUID;

public final class RequestContext {

    public record Info(String requestId, String clientIp) {
    }

    private static final ThreadLocal<Info> CURRENT = new ThreadLocal<>();

    private RequestContext() {
    }

    public static void setRequestContext(String requestId, String clientIp) {
        CURRENT.set(new Info(requestId, clientIp));
    }

    public static String getRequestId() {
        Info info = CURRENT.get();
        return info == null ? UUID.randomUUID().toString() : info.requestId();
    }

    public static String getClientIp() {
        Info info = CURRENT.get();
        return info == null ? "127.0.0.1" : info.clientIp();
    }

    public static void clearRequestContext() {
        CURRENT.remove();
    }
}
