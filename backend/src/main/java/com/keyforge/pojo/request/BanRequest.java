/**
 * 管理员封禁用户请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record BanRequest(@NotBlank String reason) {
}
