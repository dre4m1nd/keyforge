package com.keyforge.keymgmt.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReasonRequest(@NotBlank @Size(min = 4, max = 200) String reason) {
}
