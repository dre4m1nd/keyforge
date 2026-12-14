package com.keyforge.keymgmt.dto;

public record QuotaRequest(Long totalOps, Long windowOps, Integer windowSeconds) {
}
