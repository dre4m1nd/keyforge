/**
 * 签名/验签响应元数据。
 */
package com.keyforge.pojo.meta;

import java.util.UUID;

public record SignMetadata(String alg, UUID keyId, int keyVersion, String messageDigest, String userId) {
}
