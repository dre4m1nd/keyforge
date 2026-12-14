package com.keyforge.audit.dto;

import java.time.Instant;

public record CheckpointView(long lastVerifiedSeq, String lastVerifiedHash, Instant updatedAt) {
}
