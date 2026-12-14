package com.keyforge.common;

import com.keyforge.audit.AuditLevel;
import java.util.Map;
import java.util.UUID;

public record Denial(Actor actor, AuditLevel level, String action, String resourceType, String resourceId,
                     UUID ownerId, boolean adminOverride, String errorCode, Map<String, Object> detail) {
}
