/**
 * 审计事件记录与查询服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.annotation.AuditLog;
import com.keyforge.common.*;
import com.keyforge.common.exception.ApiException;
import com.keyforge.common.exception.DeniedException;
import com.keyforge.service.AuditService;
import com.keyforge.pojo.entity.AuditEventDO;
import com.keyforge.mapper.AuditEventMapper;
import com.keyforge.pojo.vo.AuditEventVO;
import com.keyforge.pojo.enums.AuditLevelEnum;
import com.keyforge.pojo.enums.ErrorCodeEnum;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AuditServiceImpl implements AuditService {

    private final AuditEventMapper mapper;
    private final Clock clock;

    public AuditServiceImpl(AuditEventMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional
    public void recordAuditEvent(Actor actor, AuditLevelEnum level, String action, String resourceType, String resourceId,
                       UUID ownerId, boolean adminOverride, String outcome, String errorCode,
                       Map<String, Object> detail) {
        insertAuditEvent(actor, level, action, resourceType, resourceId, ownerId, adminOverride, outcome, errorCode,
                detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDeniedAuditEvent(Actor actor, AuditLevelEnum level, String action, String resourceType,
                             String resourceId, UUID ownerId, boolean adminOverride, String errorCode,
                             Map<String, Object> detail) {
        insertAuditEvent(actor, level, action, resourceType, resourceId, ownerId, adminOverride, "DENIED", errorCode,
                detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDeniedAuditEvent(com.keyforge.common.Denial denial) {
        insertAuditEvent(denial.actor(), denial.level(), denial.action(), denial.resourceType(), denial.resourceId(),
                denial.ownerId(), denial.adminOverride(), "DENIED", denial.errorCode(), denial.detail());
    }

    private void insertAuditEvent(Actor actor, AuditLevelEnum level, String action, String resourceType, String resourceId,
                        UUID ownerId, boolean adminOverride, String outcome, String errorCode,
                        Map<String, Object> detail) {
        AuditEventDO row = new AuditEventDO();
        row.setTs(Instant.now(clock));
        row.setSeverity((level == null ? AuditLevelEnum.L1 : level).name());
        row.setAction(action);
        row.setActorId(actor == null ? null : actor.id());
        row.setActorRole(actor == null ? null : actor.role());
        row.setOwnerId(ownerId);
        row.setResourceType(resourceType);
        row.setResourceId(resourceId);
        row.setOutcome(outcome);
        row.setErrorCode(errorCode);
        row.setAdminOverride(adminOverride);
        row.setClientIp(RequestContext.getClientIp());
        row.setRequestId(RequestContext.getRequestId());
        row.setDetailJson(JsonMapper.shared().writeValueAsString(detail == null ? Map.of() : detail));
        mapper.insertAuditEvent(row);
    }

    @AuditLog(action = "AUDIT_QUERY", level = AuditLevelEnum.L1, resourceType = "AUDIT",
            ownerId = "#p0.id()",
            actor = "#p0",
            detail = "{'severity': #p1 == null ? '' : #p1, 'action': #p2 == null ? '' : #p2}")
    public PageResponse<AuditEventVO> listAuditEvents(Actor viewer, String severity, String action, UUID actorId,
                                              String resourceId, String outcome, Instant from, Instant to,
                                              int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        UUID viewerId = "USER".equals(viewer.role()) ? viewer.id() : null;
        long total = mapper.countAuditEvents(viewerId, severity, action, actorId, resourceId, outcome, from, to);
        var items = mapper.listAuditEvents(viewerId, severity, action, actorId, resourceId, outcome, from, to, safeSize,
                        (long) safePage * safeSize)
                .stream().map(AuditServiceImpl::toAuditEventVO).toList();
        return new PageResponse<>(items, safePage, safeSize, total);
    }

    public AuditEventVO getAuditEventBySeq(Actor viewer, long seq) {
        AuditEventDO row = mapper.getBySeq(seq);
        if (row == null) {
            throw new ApiException(ErrorCodeEnum.NOT_FOUND);
        }
        if ("USER".equals(viewer.role())
                && !viewer.id().equals(row.getActorId())
                && !viewer.id().equals(row.getOwnerId())) {
            throw new DeniedException(ErrorCodeEnum.NOT_FOUND, ErrorCodeEnum.NOT_FOUND.defaultDetail(),
                    new Denial(viewer, AuditLevelEnum.L4, "AUDIT_READ", "AUDIT", Long.toString(seq),
                            viewer.id(), false, ErrorCodeEnum.NOT_FOUND.code(), Map.of()));
        }
        return toAuditEventVO(row);
    }

    private static AuditEventVO toAuditEventVO(AuditEventDO row) {
        return new AuditEventVO(row.getSeq(), row.getTs(), row.getSeverity(), row.getAction(),
                row.getActorId(), row.getActorRole(), row.getOwnerId(), row.getResourceType(),
                row.getResourceId(), row.getOutcome(), row.getErrorCode(), row.isAdminOverride(),
                row.getClientIp(), row.getRequestId(), parseDetailJson(row.getDetailJson()));
    }

    private static Map<String, Object> parseDetailJson(String detailJson) {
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
