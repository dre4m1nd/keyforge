package com.keyforge.config;

import com.keyforge.common.ApiException;
import com.keyforge.common.ApiProblem;
import com.keyforge.common.ErrorCode;
import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.RedisConnectionFailureException;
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

    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Object> handleNotLogin(NotLoginException exception) {
        return problem(ErrorCode.INVALID_TOKEN, ErrorCode.INVALID_TOKEN.defaultDetail());
    }

    @ExceptionHandler({NotRoleException.class, NotPermissionException.class})
    public ResponseEntity<Object> handleNotRole(Exception exception) {
        return problem(ErrorCode.FORBIDDEN_ROLE, ErrorCode.FORBIDDEN_ROLE.defaultDetail());
    }

    @ExceptionHandler(RedisConnectionFailureException.class)
    public ResponseEntity<Object> handleRedis(RedisConnectionFailureException exception) {
        log.warn("redis unavailable");
        return problem(ErrorCode.DEPENDENCY_UNAVAILABLE, ErrorCode.DEPENDENCY_UNAVAILABLE.defaultDetail());
    }
    @ExceptionHandler(org.springframework.data.redis.RedisSystemException.class)
    public ResponseEntity<Object> handleRedisSystem(org.springframework.data.redis.RedisSystemException exception) {
        log.warn("redis command failed");
        return problem(ErrorCode.DEPENDENCY_UNAVAILABLE, ErrorCode.DEPENDENCY_UNAVAILABLE.defaultDetail());
    }

    @ExceptionHandler(org.springframework.dao.QueryTimeoutException.class)
    public ResponseEntity<Object> handleTimeout(org.springframework.dao.QueryTimeoutException exception) {
        String message = exception.getMessage();
        if (message != null && message.contains("Redis")) {
            log.warn("redis command timed out");
            return problem(ErrorCode.DEPENDENCY_UNAVAILABLE, ErrorCode.DEPENDENCY_UNAVAILABLE.defaultDetail());
        }
        log.error("database timeout requestId={}", com.keyforge.common.RequestContext.requestId(), exception);
        return problem(ErrorCode.INTERNAL, ErrorCode.INTERNAL.defaultDetail());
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
