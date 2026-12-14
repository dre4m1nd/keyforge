package com.keyforge.keymgmt.dto;

import java.time.Instant;

public record KeyVersionView(int version, boolean active, boolean hasMaterial, Instant createdAt) {
}
