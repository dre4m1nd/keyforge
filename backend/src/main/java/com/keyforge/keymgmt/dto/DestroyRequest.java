package com.keyforge.keymgmt.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DestroyRequest(@NotBlank @Size(min = 4, max = 200) String reason, @NotBlank String confirmName) {
}
