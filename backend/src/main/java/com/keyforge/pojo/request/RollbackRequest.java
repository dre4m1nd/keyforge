/**
 * 密钥版本回滚请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record RollbackRequest(@NotNull @Min(1) Integer version, String reason) {
}
