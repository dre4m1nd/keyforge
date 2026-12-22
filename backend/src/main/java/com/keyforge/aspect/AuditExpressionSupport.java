/**
 * 审计日志 SpEL 表达式辅助函数集合。
 */
package com.keyforge.aspect;

import com.keyforge.common.Actor;
import com.keyforge.mapper.AppCredentialMapper;
import com.keyforge.mapper.AppGrantMapper;
import com.keyforge.mapper.AppMapper;
import com.keyforge.mapper.KeyMapper;
import com.keyforge.pojo.entity.AppCredentialRow;
import com.keyforge.pojo.entity.AppRow;
import com.keyforge.pojo.entity.KeyRow;
import com.keyforge.pojo.vo.UserVO;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component("auditExpr")
public class AuditExpressionSupport {

    private final KeyMapper keyMapper;
    private final AppMapper appMapper;
    private final AppGrantMapper grantMapper;
    private final AppCredentialMapper credentialMapper;

    public AuditExpressionSupport(KeyMapper keyMapper, AppMapper appMapper, AppGrantMapper grantMapper,
                                  AppCredentialMapper credentialMapper) {
        this.keyMapper = keyMapper;
        this.appMapper = appMapper;
        this.grantMapper = grantMapper;
        this.credentialMapper = credentialMapper;
    }

    public UUID keyOwner(UUID keyId) {
        if (keyId == null) {
            return null;
        }
        KeyRow key = keyMapper.findById(keyId);
        return key == null ? null : key.getOwnerId();
    }

    public UUID appOwner(UUID appId) {
        if (appId == null) {
            return null;
        }
        AppRow app = appMapper.findById(appId);
        return app == null ? null : app.getOwnerId();
    }

    public boolean override(Actor actor, UUID ownerId) {
        return actor != null && "ADMIN".equals(actor.role()) && ownerId != null
                && !ownerId.equals(actor.id());
    }

    public Actor userActor(UserVO user) {
        return user == null ? null : new Actor(user.id(), user.username(), user.role());
    }

    public List<String> permissions(UUID appId, UUID keyId) {
        String value = grantMapper.findPermissions(appId, keyId);
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public boolean appNotRevoked(UUID appId) {
        AppRow app = appMapper.findById(appId);
        return app != null && !"REVOKED".equals(app.getState());
    }

    public boolean credentialActive(UUID appId, UUID credentialId) {
        AppCredentialRow credential = credentialMapper.findById(credentialId);
        return credential != null && appId != null && appId.equals(credential.getAppId())
                && "ACTIVE".equals(credential.getState());
    }

    public int base64Bytes(String value) {
        if (value == null) {
            return 0;
        }
        try {
            return Base64.getDecoder().decode(value).length;
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }
}
