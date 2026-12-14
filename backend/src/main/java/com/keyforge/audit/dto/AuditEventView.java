package com.keyforge.audit.dto;

import java.time.Instant;
import java.util.Map;

public record AuditEventView(long seq, Instant ts, String phase, String action, java.util.UUID actorId,
                             String actorRole, String resourceType, String resourceId, String outcome,
                             String errorCode, String clientIp, String requestId, Map<String, Object> detail,
                             String prevHash, String entryHash, String mac) {
}
