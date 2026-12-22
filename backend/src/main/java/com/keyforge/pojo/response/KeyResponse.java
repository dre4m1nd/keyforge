/**
 * 密钥操作响应，包装密钥 VO 对象。
 */
package com.keyforge.pojo.response;

import com.keyforge.pojo.entity.KeyRow;
import com.keyforge.pojo.vo.KeyVO;

public record KeyResponse(KeyVO key) {

    public static KeyResponse of(KeyRow row, boolean frozen, String frozenReason) {
        return new KeyResponse(new KeyVO(row.getId(), row.getName(), row.getType(), row.getAlgorithm(),
                row.getState(), row.getActiveVersion(), purposes(row.getPurposes()), row.getOwnerId(),
                row.getQuotaLimit(), row.getQuotaCap(), row.getQuotaUsed(), frozen, frozenReason,
                row.getCreatedAt()));
    }

    public static java.util.List<String> purposes(String purposes) {
        if (purposes == null || purposes.isBlank()) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(purposes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
