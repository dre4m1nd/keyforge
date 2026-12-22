/**
 * 调整密钥额度请求。
 */
package com.keyforge.pojo.request;

import jakarta.validation.constraints.Min;

public record KeyQuotaRequest(@Min(0) Long limit, @Min(0) Long cap) {
}
