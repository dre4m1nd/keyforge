/**
 * 业务异常，封装业务错误码与可选错误详情。
 */
package com.keyforge.common.exception;

import java.util.Map;
import java.util.Objects;

import com.keyforge.pojo.enums.ErrorCodeEnum;

public class ApiException extends RuntimeException {

    private final ErrorCodeEnum errorCode;
    private final String detail;
    private final String token;
    private final Map<String, Object> extra;

    public ApiException(ErrorCodeEnum errorCode) {
        this(errorCode, errorCode.defaultDetail(), null, Map.of());
    }

    public ApiException(ErrorCodeEnum errorCode, String detail) {
        this(errorCode, detail, null, Map.of());
    }

    public ApiException(ErrorCodeEnum errorCode, String detail, String token, Map<String, Object> extra) {
        super(Objects.requireNonNull(detail, "detail"));
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        this.detail = detail;
        this.token = token;
        this.extra = Map.copyOf(extra);
    }

    public ErrorCodeEnum errorCode() {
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
