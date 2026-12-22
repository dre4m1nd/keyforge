/**
 * 密钥列表与详情视图对象。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record KeyVO(UUID id, String name, String type, String algorithm, String state,
                      int activeVersion, List<String> purposes, UUID ownerId, long quotaLimit,
                      long quotaCap, long quotaUsed, boolean frozen, String frozenReason,
                      Instant createdAt) {
}
