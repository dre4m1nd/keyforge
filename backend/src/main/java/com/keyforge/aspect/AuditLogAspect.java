/**
 * 审计日志切面：拦截 @AuditLog 方法并在业务成功后统一写入审计事件。
 */
package com.keyforge.aspect;

import com.keyforge.annotation.AuditLog;
import com.keyforge.common.Actor;
import com.keyforge.pojo.enums.AuditLevel;
import com.keyforge.security.ActorProvider;
import com.keyforge.service.AuditService;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class AuditLogAspect {

    private final AuditService auditService;
    private final ActorProvider actorProvider;
    private final AuditExpressionSupport expressionSupport;
    private final ExpressionParser parser = new SpelExpressionParser();

    public AuditLogAspect(AuditService auditService, ActorProvider actorProvider,
                          AuditExpressionSupport expressionSupport) {
        this.auditService = auditService;
        this.actorProvider = actorProvider;
        this.expressionSupport = expressionSupport;
    }

    @Around("@annotation(auditLog)")
    public Object around(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        Actor entryActor = currentActorOrNull();
        Object[] args = joinPoint.getArgs();

        if (StringUtils.hasText(auditLog.condition())) {
            StandardEvaluationContext conditionContext = context(entryActor, args, null);
            if (!Boolean.TRUE.equals(evaluate(conditionContext, auditLog.condition(), Boolean.class))) {
                return joinPoint.proceed();
            }
        }

        Object result = joinPoint.proceed();

        StandardEvaluationContext postContext = context(entryActor, args, result);
        Actor actor = StringUtils.hasText(auditLog.actor())
                ? evaluate(postContext, auditLog.actor(), Actor.class)
                : entryActor;
        postContext.setVariable("actor", actor);

        String resourceId = evaluateString(postContext, auditLog.resourceId());
        UUID ownerId = evaluateUuid(postContext, auditLog.ownerId());
        boolean adminOverride = StringUtils.hasText(auditLog.adminOverride())
                && Boolean.TRUE.equals(evaluate(postContext, auditLog.adminOverride(), Boolean.class));
        Map<String, Object> detail = evaluateDetail(postContext, auditLog.detail());
        detail = withAppContext(actor, detail);

        AuditLevel level = adminOverride ? AuditLevel.max(auditLog.level(), AuditLevel.L3) : auditLog.level();
        auditService.record(actor, level, auditLog.action(), auditLog.resourceType(), resourceId, ownerId,
                adminOverride, "SUCCESS", null, detail);
        return result;
    }

    private StandardEvaluationContext context(Actor actor, Object[] args, Object result) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setVariable("audit", expressionSupport);
        context.setVariable("actor", actor);
        context.setVariable("result", result);
        for (int i = 0; i < args.length; i++) {
            context.setVariable("p" + i, args[i]);
        }
        return context;
    }

    private Actor currentActorOrNull() {
        try {
            return actorProvider.current();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Object evaluate(StandardEvaluationContext context, String expression) {
        return parser.parseExpression(expression).getValue(context);
    }

    private <T> T evaluate(StandardEvaluationContext context, String expression, Class<T> type) {
        return parser.parseExpression(expression).getValue(context, type);
    }

    private String evaluateString(StandardEvaluationContext context, String expression) {
        if (!StringUtils.hasText(expression)) {
            return null;
        }
        Object value = evaluate(context, expression);
        return value == null ? null : value.toString();
    }

    private UUID evaluateUuid(StandardEvaluationContext context, String expression) {
        if (!StringUtils.hasText(expression)) {
            return null;
        }
        Object value = evaluate(context, expression);
        if (value == null) {
            return null;
        }
        return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> evaluateDetail(StandardEvaluationContext context, String expression) {
        if (!StringUtils.hasText(expression)) {
            return Map.of();
        }
        Object value = evaluate(context, expression);
        if (value == null) {
            return Map.of();
        }
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalStateException("@AuditLog detail expression must return a Map");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, val) -> result.put(String.valueOf(key), val));
        return result;
    }

    private static Map<String, Object> withAppContext(Actor actor, Map<String, Object> detail) {
        if (actor == null || !actor.isApp()) {
            return detail;
        }
        Map<String, Object> enriched = new LinkedHashMap<>(detail);
        enriched.put("appId", actor.appId().toString());
        enriched.put("appName", actor.username());
        enriched.put("credentialId", actor.credentialId().toString());
        return enriched;
    }
}
