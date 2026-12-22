/**
 * 管理员创建审计员请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record CreateStaffRequest(@NotBlank String username, @NotBlank String password, @NotBlank String role) {
}
