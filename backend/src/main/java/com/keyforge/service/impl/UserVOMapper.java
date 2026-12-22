/**
 * UserRow 到 UserVO 的转换工具。
 */
package com.keyforge.service.impl;

import com.keyforge.pojo.entity.UserRow;
import com.keyforge.pojo.vo.UserVO;

public final class UserVOMapper {

    private UserVOMapper() {
    }

    public static UserVO from(UserRow row) {
        return new UserVO(row.getId(), row.getUsername(), row.getRole(), row.getState(),
                row.isMustChangePassword(), row.getQuotaLimit(), row.getQuotaUsed(), row.getBannedAt(),
                row.getBanReason(), row.getCreatedAt());
    }
}
