/**
 * 修改口令请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(@NotBlank String oldPassword, @NotBlank String newPassword) {
}
