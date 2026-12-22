/**
 * kek 表行实体。
 */
package com.keyforge.pojo.entity;

import java.time.Instant;

public class KekRow {

    private int version;
    private byte[] wrappedKey;
    private byte[] wrapNonce;
    private String state;
    private Instant createdAt;
    private Instant retiredAt;

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public byte[] getWrappedKey() {
        return wrappedKey;
    }

    public void setWrappedKey(byte[] wrappedKey) {
        this.wrappedKey = wrappedKey;
    }

    public byte[] getWrapNonce() {
        return wrapNonce;
    }

    public void setWrapNonce(byte[] wrapNonce) {
        this.wrapNonce = wrapNonce;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getRetiredAt() {
        return retiredAt;
    }

    public void setRetiredAt(Instant retiredAt) {
        this.retiredAt = retiredAt;
    }
}
