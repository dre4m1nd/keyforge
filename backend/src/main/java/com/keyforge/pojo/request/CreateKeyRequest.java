/**
 * 创建密钥请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CreateKeyRequest(@NotBlank String name, @NotBlank String type, @NotBlank String algorithm,
                               @NotEmpty List<String> purposes) {
}
