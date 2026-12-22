/**
 * SM2 公钥导出视图。
 */
package com.keyforge.pojo.vo;

import java.util.UUID;

public record PublicKeyVO(UUID keyId, int version, String algorithm, String curve, String point,
                            String userId) {
}
