/**
 * 审计日志注解，通过 AOP 统一记录业务操作成功后的审计事件。
 */
package com.keyforge.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.keyforge.pojo.enums.AuditLevelEnum;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AuditLog {

    /**
     * 审计动作编码，对应 audit_event.action。
     */
    String action();

    /**
     * 基础审计级别；管理员越权操作会至少提升为 L3。
     */
    AuditLevelEnum level() default AuditLevelEnum.L1;

    /**
     * 审计资源类型，例如 KEY、USER、APP、API。
     */
    String resourceType();

    /**
     * 资源 ID 的 SpEL 表达式；为空表示 null。
     */
    String resourceId() default "";

    /**
     * 资源属主 ID 的 SpEL 表达式；表达式结果可为 UUID 或其字符串形式。
     */
    String ownerId() default "";

    /**
     * 是否管理员越权操作的 SpEL 表达式，默认为 false。
     */
    String adminOverride() default "false";

    /**
     * 可选的操作主体 SpEL 表达式；默认使用方法执行前的当前请求主体。
     */
    String actor() default "";

    /**
     * 成功审计附加明细的 SpEL 表达式，结果应为 Map。
     */
    String detail() default "{}";

    /**
     * 执行前判断是否记录审计的 SpEL 表达式；为空表示总是记录。
     */
    String condition() default "";
}
