/**
 * 业务异常，封装业务错误码与可选错误详情。
 */
package com.keyforge.common;

import java.util.Map;
import java.util.Objects;

public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;
    private final String token;
    private final Map<String, Object> extra;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.defaultDetail(), null, Map.of());
    }

    public ApiException(ErrorCode errorCode, String detail) {
        this(errorCode, detail, null, Map.of());
    }

    public ApiException(ErrorCode errorCode, String detail, String token, Map<String, Object> extra) {
        super(Objects.requireNonNull(detail, "detail"));
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        this.detail = detail;
        this.token = token;
        this.extra = Map.copyOf(extra);
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public String detail() {
        return detail;
    }

    public String token() {
        return token;
    }

    public Map<String, Object> extra() {
        return extra;
    }
}
