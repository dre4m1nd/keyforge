/**
 * 审计日志切面：拦截 @AuditLog 方法并在业务成功后统一写入审计事件。
 */
package com.keyforge.aspect;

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

import com.keyforge.annotation.AuditLog;
import com.keyforge.common.Actor;
import com.keyforge.pojo.enums.AuditLevelEnum;
import com.keyforge.security.ActorProvider;
import com.keyforge.service.AuditService;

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
    public Object aroundAuditLog(ProceedingJoinPoint joinPoint, AuditLog auditLog) throws Throwable {
        Actor entryActor = getCurrentActorOrNull();
        Object[] args = joinPoint.getArgs();

        if (StringUtils.hasText(auditLog.condition())) {
            StandardEvaluationContext conditionContext = createEvaluationContext(entryActor, args, null);
            if (!Boolean.TRUE.equals(evaluateExpression(conditionContext, auditLog.condition(), Boolean.class))) {
                return joinPoint.proceed();
            }
        }

        Object result = joinPoint.proceed();

        StandardEvaluationContext postContext = createEvaluationContext(entryActor, args, result);
        Actor actor = StringUtils.hasText(auditLog.actor())
                ? evaluateExpression(postContext, auditLog.actor(), Actor.class)
                : entryActor;
        postContext.setVariable("actor", actor);

        String resourceId = evaluateStringExpression(postContext, auditLog.resourceId());
        UUID ownerId = evaluateUuidExpression(postContext, auditLog.ownerId());
        boolean adminOverride = StringUtils.hasText(auditLog.adminOverride())
                && Boolean.TRUE.equals(evaluateExpression(postContext, auditLog.adminOverride(), Boolean.class));
        Map<String, Object> detail = evaluateDetailExpression(postContext, auditLog.detail());
        detail = enrichAuditDetail(actor, detail);

        AuditLevelEnum level = adminOverride ? AuditLevelEnum.max(auditLog.level(), AuditLevelEnum.L3)
                : auditLog.level();
        auditService.recordAuditEvent(actor, level, auditLog.action(), auditLog.resourceType(), resourceId, ownerId,
                adminOverride, "SUCCESS", null, detail);
        return result;
    }

    private StandardEvaluationContext createEvaluationContext(Actor actor, Object[] args, Object result) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setVariable("audit", expressionSupport);
        context.setVariable("actor", actor);
        context.setVariable("result", result);
        for (int i = 0; i < args.length; i++) {
            context.setVariable("p" + i, args[i]);
        }
        return context;
    }

    private Actor getCurrentActorOrNull() {
        try {
            return actorProvider.getCurrentActor();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Object evaluateExpression(StandardEvaluationContext context, String expression) {
        return parser.parseExpression(expression).getValue(context);
    }

    private <T> T evaluateExpression(StandardEvaluationContext context, String expression, Class<T> type) {
        return parser.parseExpression(expression).getValue(context, type);
    }

    private String evaluateStringExpression(StandardEvaluationContext context, String expression) {
        if (!StringUtils.hasText(expression)) {
            return null;
        }
        Object value = evaluateExpression(context, expression);
        return value == null ? null : value.toString();
    }

    private UUID evaluateUuidExpression(StandardEvaluationContext context, String expression) {
        if (!StringUtils.hasText(expression)) {
            return null;
        }
        Object value = evaluateExpression(context, expression);
        if (value == null) {
            return null;
        }
        return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> evaluateDetailExpression(StandardEvaluationContext context, String expression) {
        if (!StringUtils.hasText(expression)) {
            return Map.of();
        }
        Object value = evaluateExpression(context, expression);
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

    private static Map<String, Object> enrichAuditDetail(Actor actor, Map<String, Object> detail) {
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
