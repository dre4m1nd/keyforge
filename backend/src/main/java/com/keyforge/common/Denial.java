/**
 * 权限拒绝上下文，记录操作主体、资源与错误码，供审计记录使用。
 */
package com.keyforge.common;

import java.util.Map;
import java.util.UUID;

import com.keyforge.pojo.enums.AuditLevelEnum;

public record Denial(Actor actor, AuditLevelEnum level, String action, String resourceType, String resourceId,
        UUID ownerId, boolean adminOverride, String errorCode, Map<String, Object> detail) {
}
