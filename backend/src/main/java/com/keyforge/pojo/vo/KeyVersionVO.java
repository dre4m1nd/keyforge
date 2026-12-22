/**
 * 密钥版本视图对象。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;

public record KeyVersionVO(int version, boolean active, boolean hasMaterial, Instant createdAt) {
}
