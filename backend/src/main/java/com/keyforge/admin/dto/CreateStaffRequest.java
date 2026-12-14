package com.keyforge.admin.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateStaffRequest(@NotBlank String username, @NotBlank String password, @NotBlank String role) {
}
