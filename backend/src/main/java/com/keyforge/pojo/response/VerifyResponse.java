/**
 * 验签响应，包含验签结果与元数据。
 */
package com.keyforge.pojo.response;

import com.keyforge.pojo.meta.SignMetadata;

public record VerifyResponse(boolean valid, SignMetadata meta) {
}
