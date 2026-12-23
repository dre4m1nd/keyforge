/**
 * REST 统一错误响应体。
 */
package com.keyforge.common;

import java.util.Map;

import com.keyforge.pojo.enums.ErrorCodeEnum;

public record ApiProblem(String type, String title, int status, String code, String detail, String requestId) {

    public static ApiProblem of(ErrorCodeEnum errorCode, String detail) {
        return new ApiProblem(
                "https://keyforge.local/errors/" + errorCode.code().toLowerCase(),
                errorCode.httpStatus().getReasonPhrase(),
                errorCode.httpStatus().value(),
                errorCode.code(),
                detail,
                RequestContext.getRequestId());
    }

    public Map<String, Object> withExtra(Map<String, Object> extra) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("type", type);
        body.put("title", title);
        body.put("status", status);
        body.put("code", code);
        body.put("detail", detail);
        body.put("requestId", requestId);
        body.putAll(extra);
        return body;
    }
}
