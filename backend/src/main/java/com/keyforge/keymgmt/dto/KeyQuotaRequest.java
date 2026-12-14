package com.keyforge.keymgmt.dto;

import jakarta.validation.constraints.Min;

public record KeyQuotaRequest(@Min(0) Long limit, @Min(0) Long cap) {
}
