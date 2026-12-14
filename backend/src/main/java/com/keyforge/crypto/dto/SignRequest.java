package com.keyforge.crypto.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SignRequest(@NotBlank String keyId, @NotNull String message) {
}
