package com.keyforge.auth.dto;

import java.time.Instant;
import java.util.UUID;

public record UserView(UUID id, String username, String role, String state, boolean mustChangePassword,
                       long quotaLimit, long quotaUsed, Instant bannedAt, String banReason,
                       Instant createdAt) {
}
