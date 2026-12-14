package com.keyforge.audit;

import com.keyforge.audit.dto.AuditEventView;
import com.keyforge.audit.dto.CheckpointView;
import com.keyforge.audit.dto.VerifyResult;
import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.PageResponse;
import com.keyforge.common.RequestContext;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditEventMapper mapper;
    private final AuditChain chain;
    private final Clock clock;
    private final AuditBatchWriter batchWriter;

    public AuditService(AuditEventMapper mapper, AuditChain chain, Clock clock, AuditBatchWriter batchWriter) {
        this.mapper = mapper;
        this.chain = chain;
        this.batchWriter = batchWriter;
        this.clock = clock;
    }

    public void record(Actor actor, String action, String resourceType, String resourceId,
                       String outcome, String errorCode, Map<String, Object> detail) {
        batchWriter.append(actor, action, resourceType, resourceId, outcome, errorCode, detail);
    }

    public long intent(Actor actor, String action, String resourceType, String resourceId,
                       Map<String, Object> detail) {
        return append(actor, "INTENT", action, resourceType, resourceId, "PENDING", null, detail);
    }

    public void result(Actor actor, String action, String resourceType, String resourceId, long intentSeq,
                       String outcome, String errorCode, Map<String, Object> detail) {
        Map<String, Object> enriched = new java.util.LinkedHashMap<>(detail == null ? Map.of() : detail);
        enriched.put("intentSeq", intentSeq);
        append(actor, "RESULT", action, resourceType, resourceId, outcome, errorCode, enriched);
    }

    private long append(Actor actor, String phase, String action, String resourceType,
                        String resourceId, String outcome, String errorCode,
                        Map<String, Object> detail) {
        synchronized (chain) {
            AuditEventRow row = new AuditEventRow();
            row.setEventId(UUID.randomUUID());
            row.setTs(Instant.now(clock));
            row.setPhase(phase);
            row.setAction(action);
            row.setActorId(actor == null ? null : actor.id());
            row.setActorRole(actor == null ? null : actor.role());
            row.setResourceType(resourceType);
            row.setResourceId(resourceId);
            row.setOutcome(outcome);
            row.setErrorCode(errorCode);
            row.setClientIp(RequestContext.clientIp());
            row.setRequestId(RequestContext.requestId());
            row.setDetailJson(CanonicalJson.write(detail == null ? Map.of() : detail));
            return appendLocked(row);
        }
    }

    public void appendExternal(AuditEventRow row) {
        synchronized (chain) {
            if (row.getEventId() == null) {
                row.setEventId(UUID.randomUUID());
            }
            if (row.getTs() == null) {
                row.setTs(Instant.now(clock));
            }
            appendLocked(row);
        }
    }

    private long appendLocked(AuditEventRow row) {
        try {
            AuditEventRow last = mapper.lastEvent();
            row.setSeq(last == null ? 1 : last.getSeq() + 1);
            row.setPrevHash(last == null ? CanonicalJson.zeroHash() : last.getEntryHash());
            row.setEntryHash(chain.entryHash(row));
            row.setMac(chain.mac(row.getEntryHash()));
            mapper.insert(row);
            return row.getSeq();
        } catch (DataAccessException e) {
            throw new ApiException(ErrorCode.AUDIT_UNAVAILABLE, "audit service is unavailable");
        }
    }

    public synchronized void verifyTail() {
        AuditEventRow last = mapper.lastEvent();
        if (last == null) {
            return;
        }
        AuditEventRow previous = last.getSeq() > 1 ? mapper.findBySeq(last.getSeq() - 1) : null;
        if (last.getSeq() > 1 && previous == null) {
            throw new IllegalStateException("audit chain is broken: missing previous entry");
        }
        byte[] expectedPrev = previous == null ? CanonicalJson.zeroHash() : previous.getEntryHash();
        byte[] expectedEntry = chain.entryHash(last);
        byte[] expectedMac = chain.mac(expectedEntry);
        if (!CanonicalJson.equal(expectedPrev, last.getPrevHash())
                || !CanonicalJson.equal(expectedEntry, last.getEntryHash())
                || !CanonicalJson.equal(expectedMac, last.getMac())) {
            throw new IllegalStateException("audit chain tail verification failed; manual recovery required");
        }
    }

    public synchronized VerifyResult verify(Actor actor, long fromSeq, long toSeq) {
        if (fromSeq < 1 || toSeq < fromSeq) {
            throw new ApiException(ErrorCode.INVALID_REQUEST, "invalid audit sequence range");
        }
        long started = System.nanoTime();
        List<AuditEventRow> rows;
        try {
            rows = mapper.findRange(fromSeq, toSeq);
        } catch (DataAccessException e) {
            throw new ApiException(ErrorCode.AUDIT_UNAVAILABLE, "audit service is unavailable");
        }
        Long firstInvalid = null;
        long expectedSeq = fromSeq;
        long checked = 0;
        byte[] prev;
        if (fromSeq == 1) {
            prev = CanonicalJson.zeroHash();
        } else {
            AuditEventRow before = mapper.findBySeq(fromSeq - 1);
            if (before == null) {
                firstInvalid = fromSeq;
                prev = null;
            } else {
                prev = before.getEntryHash();
            }
        }
        byte[] lastHash = prev;
        if (firstInvalid == null) {
            for (AuditEventRow row : rows) {
                if (row.getSeq() != expectedSeq || !CanonicalJson.equal(prev, row.getPrevHash())) {
                    firstInvalid = expectedSeq;
                    break;
                }
                byte[] entry = chain.entryHash(row);
                byte[] mac = chain.mac(entry);
                if (!CanonicalJson.equal(entry, row.getEntryHash())
                        || !CanonicalJson.equal(mac, row.getMac())) {
                    firstInvalid = row.getSeq();
                    break;
                }
                prev = row.getEntryHash();
                lastHash = prev;
                expectedSeq++;
                checked++;
            }
            if (firstInvalid == null && expectedSeq != toSeq + 1) {
                firstInvalid = expectedSeq;
            }
        }
        boolean valid = firstInvalid == null;
        AuditCheckpointRow checkpoint = mapper.checkpoint();
        long lastVerified = checkpoint == null ? 0 : checkpoint.getLastVerifiedSeq();
        if (valid && toSeq > lastVerified) {
            mapper.updateCheckpoint(toSeq, lastHash, Instant.now(clock));
            lastVerified = toSeq;
        }
        long durationMs = (System.nanoTime() - started) / 1_000_000;
        record(actor, "AUDIT_VERIFY", "AUDIT", String.valueOf(toSeq), valid ? "SUCCESS" : "FAILED",
                valid ? null : ErrorCode.INTEGRITY_FAILED.code(),
                Map.of("fromSeq", fromSeq, "toSeq", toSeq, "entriesChecked", checked));
        return new VerifyResult(valid, fromSeq, toSeq, checked, firstInvalid, lastVerified,
                new VerifyResult.Anchor(toSeq, CanonicalJson.hex(lastHash)), durationMs);
    }

    public CheckpointView checkpoint() {
        AuditCheckpointRow row = mapper.checkpoint();
        if (row == null) {
            return new CheckpointView(0, null, null);
        }
        return new CheckpointView(row.getLastVerifiedSeq(), CanonicalJson.hex(row.getLastVerifiedHash()),
                row.getUpdatedAt());
    }

    public PageResponse<AuditEventView> query(String action, UUID actorId, String resourceId, String outcome,
                                              String phase, Long fromSeq, Long toSeq, int page, int size) {
        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        List<AuditEventView> items = mapper.query(action, actorId, resourceId, outcome, phase, fromSeq, toSeq,
                        safeSize, (long) safePage * safeSize)
                .stream().map(AuditService::toView).toList();
        long total = mapper.countQuery(action, actorId, resourceId, outcome, phase, fromSeq, toSeq);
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
        return new AuditEventView(row.getSeq(), row.getTs(), row.getPhase(), row.getAction(), row.getActorId(),
                row.getActorRole(), row.getResourceType(), row.getResourceId(), row.getOutcome(),
                row.getErrorCode(), row.getClientIp(), row.getRequestId(), parseDetail(row.getDetailJson()),
                CanonicalJson.hex(row.getPrevHash()), CanonicalJson.hex(row.getEntryHash()),
                CanonicalJson.hex(row.getMac()));
    }

    private static Map<String, Object> parseDetail(String detailJson) {
        if (detailJson == null || detailJson.isBlank()) {
            return Map.of();
        }
        try {
            return tools.jackson.databind.json.JsonMapper.shared().readValue(detailJson,
                    new tools.jackson.core.type.TypeReference<Map<String, Object>>() {
                    });
        } catch (RuntimeException e) {
            return Map.of();
        }
    }
}
