package com.keyforge.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(@NotBlank @Size(min = 3, max = 64) String username,
                                @NotBlank String role,
                                @NotBlank String initialPassword) {
}
