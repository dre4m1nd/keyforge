package com.keyforge.crypto.dto;

import java.util.UUID;

public record PublicKeyView(UUID keyId, int version, String algorithm, String curve, String point,
                            String userId) {
}
