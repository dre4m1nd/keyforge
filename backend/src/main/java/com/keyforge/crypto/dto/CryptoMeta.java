package com.keyforge.crypto.dto;

import java.util.UUID;

public record CryptoMeta(UUID keyId, int keyVersion, String alg, int plaintextBytes, int envelopeBytes,
                         String requestId) {
}
