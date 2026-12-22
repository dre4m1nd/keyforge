/**
 * 加解密响应元数据。
 */
package com.keyforge.pojo.meta;

import java.util.UUID;

public record CryptoMeta(UUID keyId, int keyVersion, String alg, int plaintextBytes, int envelopeBytes,
                         String requestId) {
}
