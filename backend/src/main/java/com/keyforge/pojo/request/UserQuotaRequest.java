/**
 * 调整用户配额请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.Min;

public record UserQuotaRequest(@Min(0) long limit) {
}
