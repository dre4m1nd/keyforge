package com.keyforge.crypto.dto;

import jakarta.validation.constraints.NotBlank;

public record EncryptRequest(@NotBlank String keyId, @jakarta.validation.constraints.NotNull String plaintext,
                             String aad) {
}
