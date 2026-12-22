/**
 * 加密请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record EncryptRequest(@NotBlank String keyId, @jakarta.validation.constraints.NotNull String plaintext,
                             String aad) {
}
