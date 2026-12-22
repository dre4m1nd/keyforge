/**
 * 签名请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SignRequest(@NotBlank String keyId, @NotNull String message) {
}
