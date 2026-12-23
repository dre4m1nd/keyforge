/**
 * 请求主体模型，标识普通用户或接口接入应用，供权限校验与审计使用。
 */
package com.keyforge.common;

import java.util.UUID;

public record Actor(UUID id, String username, String role, UUID ownerId, UUID appId, UUID credentialId) {

    public Actor(UUID id, String username, String role) {
        this(id, username, role, null, null, null);
    }

    public static Actor createSystemActor() {
        return new Actor(null, "system", "SYSTEM");
    }

    public static Actor createAppActor(UUID appId, String appName, UUID ownerId, UUID credentialId) {
        return new Actor(appId, appName, "APP", ownerId, appId, credentialId);
    }

    public boolean isApp() {
        return "APP".equals(role);
    }

    public UUID getEffectiveOwnerId() {
        return ownerId != null ? ownerId : id;
    }
}
