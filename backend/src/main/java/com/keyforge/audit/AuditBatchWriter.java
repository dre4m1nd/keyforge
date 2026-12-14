package com.keyforge.audit;

import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import com.keyforge.common.RequestContext;
import com.keyforge.config.KeyForgeProperties;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Single writer thread with bounded queue and group commit. Callers wait for the
 * batch to be committed; queue saturation or ack timeout is fail-closed (KF-4001).
 */
@Component
public class AuditBatchWriter {

    private record Pending(AuditEventRow row, CompletableFuture<Void> future) {
    }

    private final AuditEventMapper mapper;
    private final AuditChain chain;
    private final Clock clock;
    private final BlockingQueue<Pending> queue;
    private final TransactionTemplate transactionTemplate;
    private final int batchSize;
    private final int flushMs;
    private final int ackTimeoutMs;
    private final Thread writer;

    public AuditBatchWriter(AuditEventMapper mapper, AuditChain chain, Clock clock,
                            KeyForgeProperties properties,
                            @Qualifier("auditTransactionManager") PlatformTransactionManager auditTransactionManager) {
        this.mapper = mapper;
        this.chain = chain;
        this.clock = clock;
        this.queue = new LinkedBlockingQueue<>(Math.max(1, properties.auditQueueCapacity()));
        this.transactionTemplate = new TransactionTemplate(auditTransactionManager);
        this.batchSize = Math.max(1, properties.auditBatchSize());
        this.flushMs = Math.max(1, properties.auditFlushMs());
        this.ackTimeoutMs = Math.max(1, properties.auditAckTimeoutMs());
        this.writer = Thread.ofPlatform().name("audit-writer").daemon(true).unstarted(this::loop);
        this.writer.start();
    }

    public void append(Actor actor, String action, String resourceType, String resourceId, String outcome,
                       String errorCode, Map<String, Object> detail) {
        AuditEventRow row = new AuditEventRow();
        row.setEventId(UUID.randomUUID());
        row.setTs(Instant.now(clock));
        row.setPhase("EVENT");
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

        Pending pending = new Pending(row, new CompletableFuture<>());
        if (!queue.offer(pending)) {
            throw new ApiException(ErrorCode.AUDIT_UNAVAILABLE, "audit queue is full");
        }
        try {
            pending.future().get(ackTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new ApiException(ErrorCode.AUDIT_UNAVAILABLE, "audit ack timed out");
        } catch (ExecutionException e) {
            throw new ApiException(ErrorCode.AUDIT_UNAVAILABLE, "audit service is unavailable");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(ErrorCode.AUDIT_UNAVAILABLE, "audit wait interrupted");
        }
    }

    private void loop() {
        List<Pending> batch = new ArrayList<>(batchSize);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                Pending first = queue.poll(flushMs, TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                batch.add(first);
                queue.drainTo(batch, batchSize - 1);
                flush(batch);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                completeFailed(batch);
            } finally {
                batch.clear();
            }
        }
    }

    private void flush(List<Pending> batch) {
        synchronized (chain) {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    AuditEventRow last = mapper.lastEvent();
                    long seq = last == null ? 1 : last.getSeq() + 1;
                    byte[] prev = last == null ? CanonicalJson.zeroHash() : last.getEntryHash();
                    for (Pending pending : batch) {
                        AuditEventRow row = pending.row();
                        row.setSeq(seq++);
                        row.setPrevHash(prev);
                        row.setEntryHash(chain.entryHash(row));
                        row.setMac(chain.mac(row.getEntryHash()));
                        mapper.insert(row);
                        prev = row.getEntryHash();
                    }
                });
                batch.forEach(pending -> pending.future().complete(null));
            } catch (RuntimeException e) {
                completeFailed(batch);
            }
        }
    }

    private static void completeFailed(List<Pending> batch) {
        for (Pending pending : batch) {
            pending.future().completeExceptionally(new IllegalStateException("audit batch failed"));
        }
    }

    @PreDestroy
    void shutdown() {
        writer.interrupt();
    }
}
