package com.keyforge.keymgmt.dto;

import java.time.Instant;
import java.util.UUID;

public record UsageView(UUID keyId, Long totalLimit, Long windowLimit, Integer windowSeconds,
                        long usedTotal, long usedWindow, Instant windowStart) {
}
