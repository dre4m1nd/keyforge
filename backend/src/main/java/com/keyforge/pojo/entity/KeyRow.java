/**
 * crypto_key 表行实体。
 */
package com.keyforge.pojo.entity;

import java.time.Instant;
import java.util.UUID;

public class KeyRow {

    private UUID id;
    private String name;
    private String type;
    private String algorithm;
    private String purposes;
    private String state;
    private UUID ownerId;
    private int activeVersion;
    private long quotaLimit;
    private long quotaCap;
    private long quotaUsed;
    private Instant createdAt;
    private Instant updatedAt;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public void setAlgorithm(String algorithm) {
        this.algorithm = algorithm;
    }

    public String getPurposes() {
        return purposes;
    }

    public void setPurposes(String purposes) {
        this.purposes = purposes;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public int getActiveVersion() {
        return activeVersion;
    }

    public void setActiveVersion(int activeVersion) {
        this.activeVersion = activeVersion;
    }

    public long getQuotaLimit() {
        return quotaLimit;
    }

    public void setQuotaLimit(long quotaLimit) {
        this.quotaLimit = quotaLimit;
    }

    public long getQuotaCap() {
        return quotaCap;
    }

    public void setQuotaCap(long quotaCap) {
        this.quotaCap = quotaCap;
    }

    public long getQuotaUsed() {
        return quotaUsed;
    }

    public void setQuotaUsed(long quotaUsed) {
        this.quotaUsed = quotaUsed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
