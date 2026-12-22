/**
 * 审计事件视图对象。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEventVO(long seq, Instant ts, String severity, String action, UUID actorId,
                             String actorRole, UUID ownerId, String resourceType, String resourceId,
                             String outcome, String errorCode, boolean adminOverride, String clientIp,
                             String requestId, Map<String, Object> detail) {
}
