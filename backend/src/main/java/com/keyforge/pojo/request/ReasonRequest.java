/**
 * 带原因的密钥状态变更请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReasonRequest(@NotBlank @Size(min = 4, max = 200) String reason) {
}
