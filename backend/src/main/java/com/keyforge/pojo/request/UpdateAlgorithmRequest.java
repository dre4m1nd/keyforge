/**
 * 更新算法策略请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.NotNull;

public record UpdateAlgorithmRequest(@NotNull Boolean enabled, String reason) {
}
