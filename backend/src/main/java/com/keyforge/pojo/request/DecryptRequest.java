/**
 * 解密请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record DecryptRequest(@NotBlank String envelope, String aad) {
}
