/**
 * 应用密钥授权视图对象。
 */
package com.keyforge.pojo.vo;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record GrantVO(UUID keyId, String keyName, String algorithm, List<String> permissions,
                        Instant createdAt) {
}
