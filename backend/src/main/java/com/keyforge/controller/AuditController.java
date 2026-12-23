/**
 * 审计事件查询接口，支持条件过滤、分页与单条详情查询。
 */
package com.keyforge.controller;

import com.keyforge.pojo.vo.AuditEventVO;
import com.keyforge.service.AuditService;
import com.keyforge.security.ActorProvider;
import com.keyforge.common.PageResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditService auditService;
    private final ActorProvider actorProvider;

    public AuditController(AuditService auditService, ActorProvider actorProvider) {
        this.auditService = auditService;
        this.actorProvider = actorProvider;
    }

    @GetMapping("/events")
    public PageResponse<AuditEventVO> listAuditEvents(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String resourceId,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return auditService.listAuditEvents(actorProvider.getCurrentActor(), severity, action, actorId, resourceId, outcome,
                from, to, page, size);
    }

    @GetMapping("/events/{seq}")
    public AuditEventVO getAuditEvent(@PathVariable long seq) {
        return auditService.getAuditEventBySeq(actorProvider.getCurrentActor(), seq);
    }
}
