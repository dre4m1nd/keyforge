package com.keyforge.audit;

import com.keyforge.audit.dto.AuditEventView;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.common.RequestContext;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AuditService {

    private final AuditEventMapper mapper;
    private final Clock clock;

    public AuditService(AuditEventMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    public void record(Actor actor, String action, String resourceType, String resourceId,
                       String outcome, String errorCode, Map<String, Object> detail) {
        AuditEventRow row = new AuditEventRow();
        row.setTs(Instant.now(clock));
        row.setAction(action);
        row.setActorId(actor == null ? null : actor.id());
        row.setActorRole(actor == null ? null : actor.role());
        row.setResourceType(resourceType);
        row.setResourceId(resourceId);
        row.setOutcome(outcome);
        row.setErrorCode(errorCode);
        row.setClientIp(RequestContext.clientIp());
        row.setRequestId(RequestContext.requestId());
        row.setDetailJson(JsonMapper.shared().writeValueAsString(detail == null ? Map.of() : detail));
        mapper.insert(row);
    }

    public PageResponse<AuditEventView> query(String action, UUID actorId, String resourceId, String outcome,
                                              Long fromSeq, Long toSeq, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        long total = mapper.countQuery(action, actorId, resourceId, outcome, fromSeq, toSeq);
        var items = mapper.query(action, actorId, resourceId, outcome, fromSeq, toSeq, safeSize,
                        (long) safePage * safeSize)
                .stream().map(AuditService::toView).toList();
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    public AuditEventView bySeq(long seq) {
        AuditEventRow row = mapper.findBySeq(seq);
        if (row == null) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        return toView(row);
    }

    private static AuditEventView toView(AuditEventRow row) {
        return new AuditEventView(row.getSeq(), row.getTs(), row.getAction(), row.getActorId(),
                row.getActorRole(), row.getResourceType(), row.getResourceId(), row.getOutcome(),
                row.getErrorCode(), row.getClientIp(), row.getRequestId(), parseDetail(row.getDetailJson()));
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
