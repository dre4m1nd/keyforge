/**
 * 登录请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank String username, @NotBlank String password) {
}
