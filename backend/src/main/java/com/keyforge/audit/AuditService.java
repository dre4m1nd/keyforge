package com.keyforge.audit;

import com.keyforge.audit.dto.AuditEventView;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.Denial;
import com.keyforge.common.DeniedException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.common.RequestContext;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AuditService {

    private final AuditEventMapper mapper;
    private final Clock clock;

    public AuditService(AuditEventMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional
    public void record(Actor actor, AuditLevel level, String action, String resourceType, String resourceId,
                       UUID ownerId, boolean adminOverride, String outcome, String errorCode,
                       Map<String, Object> detail) {
        insert(actor, level, action, resourceType, resourceId, ownerId, adminOverride, outcome, errorCode,
                detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDenied(Actor actor, AuditLevel level, String action, String resourceType,
                             String resourceId, UUID ownerId, boolean adminOverride, String errorCode,
                             Map<String, Object> detail) {
        insert(actor, level, action, resourceType, resourceId, ownerId, adminOverride, "DENIED", errorCode,
                detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDenied(com.keyforge.common.Denial denial) {
        insert(denial.actor(), denial.level(), denial.action(), denial.resourceType(), denial.resourceId(),
                denial.ownerId(), denial.adminOverride(), "DENIED", denial.errorCode(), denial.detail());
    }

    private void insert(Actor actor, AuditLevel level, String action, String resourceType, String resourceId,
                        UUID ownerId, boolean adminOverride, String outcome, String errorCode,
                        Map<String, Object> detail) {
        AuditEventRow row = new AuditEventRow();
        row.setTs(Instant.now(clock));
        row.setSeverity((level == null ? AuditLevel.L1 : level).name());
        row.setAction(action);
        row.setActorId(actor == null ? null : actor.id());
        row.setActorRole(actor == null ? null : actor.role());
        row.setOwnerId(ownerId);
        row.setResourceType(resourceType);
        row.setResourceId(resourceId);
        row.setOutcome(outcome);
        row.setErrorCode(errorCode);
        row.setAdminOverride(adminOverride);
        row.setClientIp(RequestContext.clientIp());
        row.setRequestId(RequestContext.requestId());
        row.setDetailJson(JsonMapper.shared().writeValueAsString(detail == null ? Map.of() : detail));
        mapper.insert(row);
    }

    public PageResponse<AuditEventView> query(Actor viewer, String severity, String action, UUID actorId,
                                              String resourceId, String outcome, Instant from, Instant to,
                                              int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        UUID viewerId = "USER".equals(viewer.role()) ? viewer.id() : null;
        long total = mapper.countQuery(viewerId, severity, action, actorId, resourceId, outcome, from, to);
        var items = mapper.query(viewerId, severity, action, actorId, resourceId, outcome, from, to, safeSize,
                        (long) safePage * safeSize)
                .stream().map(AuditService::toView).toList();
        record(viewer, AuditLevel.L1, "AUDIT_QUERY", "AUDIT", null, viewer.id(), false, "SUCCESS", null,
                Map.of("severity", severity == null ? "" : severity, "action", action == null ? "" : action));
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    public AuditEventView bySeq(Actor viewer, long seq) {
        AuditEventRow row = mapper.findBySeq(seq);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        if ("USER".equals(viewer.role())
                && !viewer.id().equals(row.getActorId())
                && !viewer.id().equals(row.getOwnerId())) {
            throw new DeniedException(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.defaultDetail(),
                    new Denial(viewer, AuditLevel.L4, "AUDIT_READ", "AUDIT", Long.toString(seq),
                            viewer.id(), false, ErrorCode.NOT_FOUND.code(), Map.of()));
        }
        return toView(row);
    }

    private static AuditEventView toView(AuditEventRow row) {
        return new AuditEventView(row.getSeq(), row.getTs(), row.getSeverity(), row.getAction(),
                row.getActorId(), row.getActorRole(), row.getOwnerId(), row.getResourceType(),
                row.getResourceId(), row.getOutcome(), row.getErrorCode(), row.isAdminOverride(),
                row.getClientIp(), row.getRequestId(), parseDetail(row.getDetailJson()));
    }

    private static Map<String, Object> parseDetail(String detailJson) {
        if (detailJson == null || detailJson.isBlank()) {
            return Map.of();
        }
        try {
            return JsonMapper.shared().readValue(detailJson,
                    new tools.jackson.core.type.TypeReference<Map<String, Object>>() {
                    });
        } catch (RuntimeException e) {
            return Map.of();
        }
    }
}
