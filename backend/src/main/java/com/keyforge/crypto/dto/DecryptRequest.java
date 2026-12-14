package com.keyforge.crypto.dto;

import jakarta.validation.constraints.NotBlank;

public record DecryptRequest(@NotBlank String envelope, String aad) {
}
