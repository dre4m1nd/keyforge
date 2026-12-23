/**
 * 签名响应，包含签名结果与元数据。
 */
package com.keyforge.pojo.response;

import com.keyforge.pojo.meta.SignMetadata;

public record SignResponse(String signature, SignMetadata meta) {
}
