/**
 * 销毁密钥请求，要求原因与确认名称。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DestroyRequest(@NotBlank @Size(min = 4, max = 200) String reason, @NotBlank String confirmName) {
}
