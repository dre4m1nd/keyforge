package com.keyforge.crypto.dto;

import java.util.UUID;

public record SignMeta(String alg, UUID keyId, int keyVersion, String messageDigest, String userId) {
}
