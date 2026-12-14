package com.keyforge.algorithm.dto;

import java.time.Instant;

public record AlgorithmView(String algorithm, boolean enabled, String reason, Instant updatedAt) {
}
