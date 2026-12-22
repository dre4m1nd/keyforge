/**
 * 用户视图对象。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;
import java.util.UUID;

public record UserVO(UUID id, String username, String role, String state, boolean mustChangePassword,
                       long quotaLimit, long quotaUsed, Instant bannedAt, String banReason,
                       Instant createdAt) {
}
