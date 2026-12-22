/**
 * 加密响应，包含 KFEN 信封与运算元数据。
 */
package com.keyforge.pojo.response;

import com.keyforge.pojo.meta.CryptoMeta;

public record EncryptResponse(String envelope, CryptoMeta meta) {
}
