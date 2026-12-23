/**
 * KeyForge 业务错误码定义。
 */
package com.keyforge.pojo.enums;

import org.springframework.http.HttpStatus;

public enum ErrorCodeEnum {
    INVALID_CREDENTIALS("KF-1001", HttpStatus.UNAUTHORIZED, "invalid credentials"),
    INVALID_TOKEN("KF-1002", HttpStatus.UNAUTHORIZED, "invalid or expired token"),
    PASSWORD_CHANGE_REQUIRED("KF-1003", HttpStatus.FORBIDDEN, "password change required"),
    ACCOUNT_LOCKED("KF-1004", HttpStatus.FORBIDDEN, "account locked, disabled or banned"),
    ACCOUNT_EXISTS("KF-1005", HttpStatus.CONFLICT, "username already exists"),
    FORBIDDEN_ROLE("KF-2001", HttpStatus.FORBIDDEN, "role is not allowed to perform this operation"),
    NOT_FOUND("KF-2002", HttpStatus.NOT_FOUND, "resource not found"),
    INVALID_STATE("KF-2003", HttpStatus.CONFLICT, "resource state does not allow this operation"),
    QUOTA_EXCEEDED("KF-2007", HttpStatus.TOO_MANY_REQUESTS, "key or account quota exceeded"),
    RATE_LIMITED("KF-2008", HttpStatus.TOO_MANY_REQUESTS, "too many requests"),
    ALGORITHM_DISABLED("KF-2009", HttpStatus.FORBIDDEN, "algorithm is disabled"),
    KEY_FROZEN("KF-2010", HttpStatus.FORBIDDEN, "key is frozen because its owner is banned"),
    INVALID_REQUEST("KF-3001", HttpStatus.BAD_REQUEST, "invalid request"),
    INTEGRITY_FAILED("KF-3002", HttpStatus.BAD_REQUEST, "integrity check failed"),
    UNSUPPORTED("KF-3003", HttpStatus.BAD_REQUEST, "unsupported envelope version, algorithm or purpose"),
    PAYLOAD_TOO_LARGE("KF-3004", HttpStatus.PAYLOAD_TOO_LARGE, "payload too large"),
    INTERNAL("KF-5001", HttpStatus.INTERNAL_SERVER_ERROR, "internal error");

    private final String code;
    private final HttpStatus httpStatus;
    private final String defaultDetail;

    ErrorCodeEnum(String code, HttpStatus httpStatus, String defaultDetail) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultDetail = defaultDetail;
    }

    public String code() {
        return code;
    }

    public HttpStatus httpStatus() {
        return httpStatus;
    }

    public String defaultDetail() {
        return defaultDetail;
    }
}
