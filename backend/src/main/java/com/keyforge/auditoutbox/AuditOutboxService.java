package com.keyforge.auditoutbox;

import com.keyforge.audit.AuditEventRow;
import com.keyforge.audit.AuditService;
import com.keyforge.audit.CanonicalJson;
import com.keyforge.common.Actor;
import com.keyforge.common.RequestContext;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AuditOutboxService {

    private static final Logger log = LoggerFactory.getLogger(AuditOutboxService.class);
    private static final int MAX_ATTEMPTS = 10;

    private final AuditOutboxMapper mapper;
    private final AuditService auditService;
    private final Clock clock;

    public AuditOutboxService(AuditOutboxMapper mapper, AuditService auditService, Clock clock) {
        this.mapper = mapper;
        this.auditService = auditService;
        this.clock = clock;
    }

    public void enqueueResult(Actor actor, String action, String resourceType, String resourceId, long intentSeq,
                              String outcome, String errorCode, Map<String, Object> detail) {
        AuditEventRow row = new AuditEventRow();
        row.setEventId(UUID.randomUUID());
        row.setTs(Instant.now(clock));
        row.setPhase("RESULT");
        row.setAction(action);
        row.setActorId(actor == null ? null : actor.id());
        row.setActorRole(actor == null ? null : actor.role());
        row.setResourceType(resourceType);
        row.setResourceId(resourceId);
        row.setOutcome(outcome);
        row.setErrorCode(errorCode);
        row.setClientIp(RequestContext.clientIp());
        row.setRequestId(RequestContext.requestId());
        Map<String, Object> enriched = new java.util.LinkedHashMap<>(detail == null ? Map.of() : detail);
        enriched.put("intentSeq", intentSeq);
        row.setDetailJson(CanonicalJson.write(enriched));

        AuditOutboxRow outbox = new AuditOutboxRow();
        outbox.setId(row.getEventId());
        outbox.setEventJson(JsonMapper.shared().writeValueAsString(row));
        outbox.setState("PENDING");
        outbox.setAttempts(0);
        outbox.setNextAttemptAt(Instant.now(clock));
        outbox.setCreatedAt(Instant.now(clock));
        mapper.insert(outbox);
    }

    @Scheduled(fixedDelayString = "${keyforge.audit-outbox-retry-ms:5000}")
    public void retryPending() {
        for (AuditOutboxRow outbox : mapper.pending()) {
            try {
                AuditEventRow row = JsonMapper.shared().readValue(outbox.getEventJson(), AuditEventRow.class);
                auditService.appendExternal(row);
                mapper.markDone(outbox.getId());
            } catch (RuntimeException e) {
                int attempts = outbox.getAttempts() + 1;
                long backoffSeconds = Math.min(60, 1L << Math.min(attempts, 6));
                mapper.retryLater(outbox.getId(), Instant.now(clock).plusSeconds(backoffSeconds), MAX_ATTEMPTS);
                log.warn("audit outbox retry failed id={} attempts={}", outbox.getId(), attempts);
            }
        }
    }
}
