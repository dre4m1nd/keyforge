package com.keyforge.admin.dto;

import jakarta.validation.constraints.Min;

public record UserQuotaRequest(@Min(0) long limit) {
}
