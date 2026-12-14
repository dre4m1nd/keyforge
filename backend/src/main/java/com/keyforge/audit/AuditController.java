package com.keyforge.audit;

import com.keyforge.audit.dto.AuditEventView;
import com.keyforge.common.PageResponse;
import cn.dev33.satoken.annotation.SaCheckRole;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/audit", "/audit"})
@SaCheckRole("AUDITOR")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/events")
    public PageResponse<AuditEventView> events(@RequestParam(required = false) String action,
                                               @RequestParam(required = false) UUID actorId,
                                               @RequestParam(required = false) String resourceId,
                                               @RequestParam(required = false) String outcome,
                                               @RequestParam(required = false) Long fromSeq,
                                               @RequestParam(required = false) Long toSeq,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return auditService.query(action, actorId, resourceId, outcome, fromSeq, toSeq, page, size);
    }

    @GetMapping("/events/{seq}")
    public AuditEventView event(@PathVariable long seq) {
        return auditService.bySeq(seq);
    }
}
