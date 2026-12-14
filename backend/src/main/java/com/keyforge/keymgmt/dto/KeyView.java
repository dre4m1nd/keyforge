package com.keyforge.keymgmt.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record KeyView(UUID id, String name, String type, String algorithm, String state,
                      int activeVersion, List<String> purposes, UUID ownerId, long quotaLimit,
                      long quotaCap, long quotaUsed, boolean frozen, String frozenReason,
                      Instant createdAt) {
}
