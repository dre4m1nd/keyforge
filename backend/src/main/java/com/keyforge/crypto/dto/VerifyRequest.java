package com.keyforge.crypto.dto;

import jakarta.validation.constraints.NotBlank;

public record VerifyRequest(@NotBlank String keyId, @NotBlank String message, @NotBlank String signature) {
}
