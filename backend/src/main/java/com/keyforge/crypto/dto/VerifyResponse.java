package com.keyforge.crypto.dto;

public record VerifyResponse(boolean valid, SignMeta meta) {
}
