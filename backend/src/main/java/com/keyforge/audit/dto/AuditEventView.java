package com.keyforge.audit.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditEventView(long seq, Instant ts, String action, UUID actorId, String actorRole,
                             String resourceType, String resourceId, String outcome, String errorCode,
                             String clientIp, String requestId, Map<String, Object> detail) {
}
