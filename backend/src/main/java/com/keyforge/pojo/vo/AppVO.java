/**
 * 接入应用视图对象，包含应用状态、密钥授权与凭证摘要。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AppVO(UUID id, UUID ownerId, String ownerUsername, String name, String description,
                      String state, List<GrantVO> grants, List<CredentialVO> credentials,
                      Instant createdAt, Instant updatedAt) {
}
