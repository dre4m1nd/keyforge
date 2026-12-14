package com.keyforge.keymgmt.dto;

import java.time.Instant;

public record KeyVersionView(int version, String state, Instant createdAt, Instant activatedAt,
                             String publicDigest) {
}
