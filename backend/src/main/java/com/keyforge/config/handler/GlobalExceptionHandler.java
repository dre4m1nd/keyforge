/**
 * REST 全局异常处理器，将业务、参数与系统异常转换为统一错误响应。
 */
package com.keyforge.config.handler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.keyforge.common.ApiProblem;
import com.keyforge.common.exception.ApiException;
import com.keyforge.common.exception.DeniedException;
import com.keyforge.common.exception.RateLimitException;
import com.keyforge.pojo.enums.AuditLevelEnum;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.security.ActorProvider;
import com.keyforge.service.AuditService;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final AuditService auditService;
    private final ActorProvider actorProvider;

    public GlobalExceptionHandler(AuditService auditService, ActorProvider actorProvider) {
        this.auditService = auditService;
        this.actorProvider = actorProvider;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Object> handleApiException(ApiException exception) {
        ApiProblem problem = ApiProblem.of(exception.errorCode(), exception.detail());
        Object body = exception.extra().isEmpty() ? problem : problem.withExtra(exception.extra());
        return ResponseEntity.status(exception.errorCode().httpStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class })
    public ResponseEntity<Object> handleBadRequestException(Exception exception) {
        return createProblemResponse(ErrorCodeEnum.INVALID_REQUEST, "request body or parameters are invalid");
    }

    @ExceptionHandler(DeniedException.class)
    public ResponseEntity<Object> handleDeniedException(DeniedException exception) {
        auditService.recordDeniedAuditEvent(exception.denial());
        if (exception instanceof RateLimitException rateLimit) {
            return ResponseEntity.status(ErrorCodeEnum.RATE_LIMITED.httpStatus())
                    .header("Retry-After", Long.toString(rateLimit.retryAfterSeconds()))
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(ApiProblem.of(ErrorCodeEnum.RATE_LIMITED, exception.detail()));
        }
        return handleApiException(exception);
    }

    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Object> handleNotLoginException(NotLoginException exception) {
        return createProblemResponse(ErrorCodeEnum.INVALID_TOKEN, ErrorCodeEnum.INVALID_TOKEN.defaultDetail());
    }

    @ExceptionHandler({ NotRoleException.class, NotPermissionException.class })
    public ResponseEntity<Object> handleNotRoleException(Exception exception) {
        try {
            auditService.recordDeniedAuditEvent(actorProvider.getCurrentActor(), AuditLevelEnum.L4, "ACCESS_DENIED",
                    "API", null,
                    null, false, ErrorCodeEnum.FORBIDDEN_ROLE.code(), java.util.Map.of());
        } catch (RuntimeException auditFailure) {
            log.warn("could not record role denial audit event", auditFailure);
        }
        return createProblemResponse(ErrorCodeEnum.FORBIDDEN_ROLE, ErrorCodeEnum.FORBIDDEN_ROLE.defaultDetail());
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Object> handleDatabaseException(DataAccessException exception) {
        log.error("database failure requestId={}", com.keyforge.common.RequestContext.getRequestId(), exception);
        return createProblemResponse(ErrorCodeEnum.INTERNAL, ErrorCodeEnum.INTERNAL.defaultDetail());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpectedException(Exception exception) {
        log.error("unexpected failure requestId={}", com.keyforge.common.RequestContext.getRequestId(), exception);
        return createProblemResponse(ErrorCodeEnum.INTERNAL, ErrorCodeEnum.INTERNAL.defaultDetail());
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<Object> handleMissingResourceException(
            org.springframework.web.servlet.resource.NoResourceFoundException exception) {
        return createProblemResponse(ErrorCodeEnum.NOT_FOUND, ErrorCodeEnum.NOT_FOUND.defaultDetail());
    }

    private static ResponseEntity<Object> createProblemResponse(ErrorCodeEnum code, String detail) {
        return ResponseEntity.status(code.httpStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblem.of(code, detail));
    }
}
