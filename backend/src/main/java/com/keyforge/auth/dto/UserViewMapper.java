package com.keyforge.auth.dto;

import com.keyforge.auth.UserRow;

public final class UserViewMapper {

    private UserViewMapper() {
    }

    public static UserView from(UserRow row) {
        return new UserView(row.getId(), row.getUsername(), row.getRole(), row.getState(),
                row.isMustChangePassword(), row.getQuotaLimit(), row.getQuotaUsed(), row.getBannedAt(),
                row.getBanReason(), row.getCreatedAt());
    }
}
