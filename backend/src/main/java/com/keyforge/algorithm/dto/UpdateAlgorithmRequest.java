package com.keyforge.algorithm.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateAlgorithmRequest(@NotNull Boolean enabled, String reason) {
}
