/**
 * 接入应用凭证认证与授权查询服务实现。
 */
package com.keyforge.service.impl;

import com.keyforge.service.AppAccessService;
import com.keyforge.pojo.entity.AppCredentialDO;
import com.keyforge.pojo.entity.AppDO;
import com.keyforge.mapper.AppCredentialMapper;
import com.keyforge.mapper.AppGrantMapper;
import com.keyforge.mapper.AppMapper;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.common.Actor;
import com.keyforge.common.exception.ApiException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppAccessServiceImpl implements AppAccessService {

    private final AppMapper appMapper;
    private final AppCredentialMapper credentialMapper;
    private final AppGrantMapper grantMapper;
    private final UserMapper userMapper;
    private final Clock clock;

    public AppAccessServiceImpl(AppMapper appMapper, AppCredentialMapper credentialMapper,
                            AppGrantMapper grantMapper, UserMapper userMapper, Clock clock) {
        this.appMapper = appMapper;
        this.credentialMapper = credentialMapper;
        this.grantMapper = grantMapper;
        this.userMapper = userMapper;
        this.clock = clock;
    }

    @Transactional
    public Actor authenticateApp(String token) {
        if (token == null || !token.startsWith("kf_")) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        String rest = token.substring(3);
        int dot = rest.indexOf('.');
        if (dot <= 0 || dot == rest.length() - 1) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        String accessKeyId = rest.substring(0, dot);
        String secret = rest.substring(dot + 1);
        AppCredentialDO credential = credentialMapper.getByAccessKeyId(accessKeyId);
        if (credential == null || !"ACTIVE".equals(credential.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        String expected = hashSecret(accessKeyId, secret);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                credential.getSecretHash().getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        AppDO app = appMapper.getById(credential.getAppId());
        if (app == null || !"ACTIVE".equals(app.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        UserDO owner = userMapper.getById(app.getOwnerId());
        if (owner == null || !"ACTIVE".equals(owner.getState())) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        Instant now = Instant.now(clock);
        credentialMapper.updateLastUsed(credential.getId(), now, now.minusSeconds(60));
        return Actor.createAppActor(app.getId(), app.getName(), app.getOwnerId(), credential.getId());
    }

    public Set<String> getGrantPermissions(UUID appId, UUID keyId) {
        String permissions = grantMapper.getPermissions(appId, keyId);
        if (permissions == null || permissions.isBlank()) {
            return Set.of();
        }
        return java.util.Arrays.stream(permissions.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    static String hashSecret(String accessKeyId, String secret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((accessKeyId + ":" + secret).getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(hash.length * 2);
            for (byte value : hash) {
                out.append(Character.forDigit((value >> 4) & 0xF, 16));
                out.append(Character.forDigit(value & 0xF, 16));
            }
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
