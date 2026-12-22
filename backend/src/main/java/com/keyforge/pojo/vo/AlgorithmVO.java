/**
 * 算法策略视图对象。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;

public record AlgorithmVO(String algorithm, boolean enabled, String reason, Instant updatedAt) {
}
