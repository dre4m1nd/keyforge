package com.keyforge.audit;

import java.time.Instant;

public class AuditCheckpointRow {

    private long lastVerifiedSeq;
    private byte[] lastVerifiedHash;
    private Instant updatedAt;

    public long getLastVerifiedSeq() {
        return lastVerifiedSeq;
    }

    public void setLastVerifiedSeq(long lastVerifiedSeq) {
        this.lastVerifiedSeq = lastVerifiedSeq;
    }

    public byte[] getLastVerifiedHash() {
        return lastVerifiedHash;
    }

    public void setLastVerifiedHash(byte[] lastVerifiedHash) {
        this.lastVerifiedHash = lastVerifiedHash;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
