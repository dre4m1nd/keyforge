/**
 * 解密响应，包含明文与运算元数据。
 */
package com.keyforge.pojo.response;

import com.keyforge.pojo.meta.CryptoMetadata;

public record DecryptResponse(String plaintext, CryptoMetadata meta) {
}
