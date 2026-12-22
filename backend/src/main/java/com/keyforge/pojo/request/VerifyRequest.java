/**
 * 验签请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record VerifyRequest(@NotBlank String keyId, @NotBlank String message, @NotBlank String signature) {
}
