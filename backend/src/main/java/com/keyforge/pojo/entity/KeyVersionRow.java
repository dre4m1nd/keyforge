/**
 * key_version 表行实体。
 */
package com.keyforge.pojo.entity;

import java.time.Instant;
import java.util.UUID;

public class KeyVersionRow {

    private UUID keyId;
    private int version;
    private byte[] wrappedMaterial;
    private int wrapKekVersion;
    private byte[] publicMaterial;
    private Instant createdAt;

    public UUID getKeyId() {
        return keyId;
    }

    public void setKeyId(UUID keyId) {
        this.keyId = keyId;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public byte[] getWrappedMaterial() {
        return wrappedMaterial;
    }

    public void setWrappedMaterial(byte[] wrappedMaterial) {
        this.wrappedMaterial = wrappedMaterial;
    }

    public int getWrapKekVersion() {
        return wrapKekVersion;
    }

    public void setWrapKekVersion(int wrapKekVersion) {
        this.wrapKekVersion = wrapKekVersion;
    }

    public byte[] getPublicMaterial() {
        return publicMaterial;
    }

    public void setPublicMaterial(byte[] publicMaterial) {
        this.publicMaterial = publicMaterial;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
