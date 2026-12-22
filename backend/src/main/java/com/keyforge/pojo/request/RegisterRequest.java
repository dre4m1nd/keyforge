/**
 * 用户自助注册请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record RegisterRequest(@NotBlank String username, @NotBlank String password) {
}
