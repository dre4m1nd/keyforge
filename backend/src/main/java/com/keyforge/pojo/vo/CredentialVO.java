/**
 * 应用访问凭证视图对象。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;
import java.util.UUID;

public record CredentialVO(UUID id, String accessKeyId, String secretHint, String state, String note,
                             Instant lastUsedAt, Instant createdAt, Instant revokedAt) {
}
