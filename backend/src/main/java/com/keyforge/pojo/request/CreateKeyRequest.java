/**
 * 创建密钥请求。
 */
package com.keyforge.pojo.request;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

public record CreateKeyRequest(@NotBlank String name, @NotBlank String type, @NotBlank String algorithm,
        @NotEmpty List<String> purposes) {
}
