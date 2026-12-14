package com.keyforge.keymgmt;

import java.time.Instant;
import java.util.UUID;

public class KeyVersionRow {

    private UUID keyId;
    private int version;
    private String state;
    private byte[] wrappedMaterial;
    private byte[] wrapNonce;
    private String wrapAlg;
    private int wrapKekVersion;
    private byte[] publicMaterial;
    private Instant createdAt;
    private Instant activatedAt;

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

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public byte[] getWrappedMaterial() {
        return wrappedMaterial;
    }

    public void setWrappedMaterial(byte[] wrappedMaterial) {
        this.wrappedMaterial = wrappedMaterial;
    }

    public byte[] getWrapNonce() {
        return wrapNonce;
    }

    public void setWrapNonce(byte[] wrapNonce) {
        this.wrapNonce = wrapNonce;
    }

    public String getWrapAlg() {
        return wrapAlg;
    }

    public void setWrapAlg(String wrapAlg) {
        this.wrapAlg = wrapAlg;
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

    public Instant getActivatedAt() {
        return activatedAt;
    }

    public void setActivatedAt(Instant activatedAt) {
        this.activatedAt = activatedAt;
    }
}
