package com.keyforge.admin.dto;

import jakarta.validation.constraints.NotBlank;

public record BanRequest(@NotBlank String reason) {
}
