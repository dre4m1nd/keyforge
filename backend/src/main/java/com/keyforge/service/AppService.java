/**
 * 接入应用、凭证与密钥授权管理服务接口。
 */
package com.keyforge.service;

import com.keyforge.pojo.vo.AppVO;
import com.keyforge.pojo.request.CreateAppRequest;
import com.keyforge.pojo.request.CreateCredentialRequest;
import com.keyforge.pojo.response.CredentialSecretResponse;
import com.keyforge.pojo.vo.CredentialVO;
import com.keyforge.pojo.request.GrantRequest;
import com.keyforge.pojo.request.UpdateAppRequest;
import com.keyforge.pojo.request.UpdateCredentialRequest;
import java.util.List;
import java.util.UUID;

public interface AppService {

    List<AppVO> listApps();

    AppVO createApp(CreateAppRequest request);

    AppVO updateApp(UUID appId, UpdateAppRequest request);

    AppVO revokeApp(UUID appId);

    CredentialSecretResponse createAppCredential(UUID appId, CreateCredentialRequest request);

    CredentialVO updateAppCredentialNote(UUID appId, UUID credentialId, UpdateCredentialRequest request);

    CredentialVO revokeAppCredential(UUID appId, UUID credentialId);

    AppVO saveAppGrant(UUID appId, UUID keyId, GrantRequest request);

    AppVO deleteAppGrant(UUID appId, UUID keyId);
}
