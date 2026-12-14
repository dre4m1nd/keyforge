package com.keyforge.keymgmt.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record RollbackRequest(@NotNull @Min(1) Integer version, String reason) {
}
