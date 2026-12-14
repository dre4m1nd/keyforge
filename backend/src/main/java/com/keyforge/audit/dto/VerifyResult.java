package com.keyforge.audit.dto;

public record VerifyResult(boolean valid, long fromSeq, long toSeq, long entriesChecked,
                           Long firstInvalidSeq, long lastVerifiedSeq, Anchor anchor, long durationMs) {

    public record Anchor(long seq, String hash) {
    }
}
