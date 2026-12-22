/**
 * 审计事件记录与查询服务接口。
 */
package com.keyforge.service;

import com.keyforge.common.Actor;
import com.keyforge.common.Denial;
import com.keyforge.common.PageResponse;
import com.keyforge.pojo.vo.AuditEventVO;
import com.keyforge.pojo.enums.AuditLevel;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public interface AuditService {

    void record(Actor actor, AuditLevel level, String action, String resourceType, String resourceId,
                UUID ownerId, boolean adminOverride, String outcome, String errorCode,
                Map<String, Object> detail);

    void recordDenied(Actor actor, AuditLevel level, String action, String resourceType, String resourceId,
                      UUID ownerId, boolean adminOverride, String errorCode, Map<String, Object> detail);

    void recordDenied(Denial denial);

    PageResponse<AuditEventVO> query(Actor viewer, String severity, String action, UUID actorId,
                                       String resourceId, String outcome, Instant from, Instant to,
                                       int page, int size);

    AuditEventVO bySeq(Actor viewer, long seq);
}
