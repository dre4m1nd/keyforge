package com.keyforge.usage;

import java.time.Instant;
import java.util.UUID;

public class KeyQuotaRow {

    private UUID keyId;
    private Long totalLimit;
    private Long windowLimit;
    private Integer windowSeconds;
    private long usedTotal;
    private long usedWindow;
    private Instant windowStart;
    private long rowVersion;

    public UUID getKeyId() {
        return keyId;
    }

    public void setKeyId(UUID keyId) {
        this.keyId = keyId;
    }

    public Long getTotalLimit() {
        return totalLimit;
    }

    public void setTotalLimit(Long totalLimit) {
        this.totalLimit = totalLimit;
    }

    public Long getWindowLimit() {
        return windowLimit;
    }

    public void setWindowLimit(Long windowLimit) {
        this.windowLimit = windowLimit;
    }

    public Integer getWindowSeconds() {
        return windowSeconds;
    }

    public void setWindowSeconds(Integer windowSeconds) {
        this.windowSeconds = windowSeconds;
    }

    public long getUsedTotal() {
        return usedTotal;
    }

    public void setUsedTotal(long usedTotal) {
        this.usedTotal = usedTotal;
    }

    public long getUsedWindow() {
        return usedWindow;
    }

    public void setUsedWindow(long usedWindow) {
        this.usedWindow = usedWindow;
    }

    public Instant getWindowStart() {
        return windowStart;
    }

    public void setWindowStart(Instant windowStart) {
        this.windowStart = windowStart;
    }

    public long getRowVersion() {
        return rowVersion;
    }

    public void setRowVersion(long rowVersion) {
        this.rowVersion = rowVersion;
    }
}
