/**
 * REST 全局异常处理器，将业务、参数与系统异常转换为统一错误响应。
 */
package com.keyforge.config;

import com.keyforge.common.ApiException;
import com.keyforge.common.ApiProblem;
import com.keyforge.pojo.enums.AuditLevel;
import com.keyforge.service.AuditService;
import com.keyforge.security.ActorProvider;
import com.keyforge.common.DeniedException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.RateLimitException;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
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
    public ResponseEntity<Object> handleApi(ApiException exception) {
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
            HttpMessageNotReadableException.class})
    public ResponseEntity<Object> handleBadRequest(Exception exception) {
        return problem(ErrorCode.INVALID_REQUEST, "request body or parameters are invalid");
    }

    @ExceptionHandler(DeniedException.class)
    public ResponseEntity<Object> handleDenied(DeniedException exception) {
        auditService.recordDenied(exception.denial());
        if (exception instanceof RateLimitException rateLimit) {
            return ResponseEntity.status(ErrorCode.RATE_LIMITED.httpStatus())
                    .header("Retry-After", Long.toString(rateLimit.retryAfterSeconds()))
                    .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                    .body(ApiProblem.of(ErrorCode.RATE_LIMITED, exception.detail()));
        }
        return handleApi(exception);
    }

    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Object> handleNotLogin(NotLoginException exception) {
        return problem(ErrorCode.INVALID_TOKEN, ErrorCode.INVALID_TOKEN.defaultDetail());
    }

    @ExceptionHandler({NotRoleException.class, NotPermissionException.class})
    public ResponseEntity<Object> handleNotRole(Exception exception) {
        try {
            auditService.recordDenied(actorProvider.current(), AuditLevel.L4, "ACCESS_DENIED", "API", null,
                    null, false, ErrorCode.FORBIDDEN_ROLE.code(), java.util.Map.of());
        } catch (RuntimeException auditFailure) {
            log.warn("could not record role denial", auditFailure);
        }
        return problem(ErrorCode.FORBIDDEN_ROLE, ErrorCode.FORBIDDEN_ROLE.defaultDetail());
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Object> handleDatabase(DataAccessException exception) {
        log.error("database failure requestId={}", com.keyforge.common.RequestContext.requestId(), exception);
        return problem(ErrorCode.INTERNAL, ErrorCode.INTERNAL.defaultDetail());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception exception) {
        log.error("unexpected failure requestId={}", com.keyforge.common.RequestContext.requestId(), exception);
        return problem(ErrorCode.INTERNAL, ErrorCode.INTERNAL.defaultDetail());
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<Object> handleMissingResource(
            org.springframework.web.servlet.resource.NoResourceFoundException exception) {
        return problem(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.defaultDetail());
    }

    private static ResponseEntity<Object> problem(ErrorCode code, String detail) {
        return ResponseEntity.status(code.httpStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(ApiProblem.of(code, detail));
    }
}
