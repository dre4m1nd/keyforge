/**
 * 密钥生命周期与额度管理服务接口。
 */
package com.keyforge.service;

import java.util.List;
import java.util.UUID;

import com.keyforge.common.PageResponse;
import com.keyforge.pojo.request.CreateKeyRequest;
import com.keyforge.pojo.response.KeyResponse;
import com.keyforge.pojo.vo.KeyVO;
import com.keyforge.pojo.vo.KeyVersionVO;

public interface KeyLifecycleService {

    KeyResponse createKey(CreateKeyRequest request);

    PageResponse<KeyVO> listKeys(String state, String type, UUID ownerId, int page, int size);

    List<KeyVersionVO> listKeyVersions(UUID keyId);

    KeyResponse rotateKey(UUID keyId);

    KeyResponse rollbackKey(UUID keyId, int version, String reason);

    KeyResponse revokeKey(UUID keyId, String reason);

    KeyResponse destroyKey(UUID keyId, String reason, String confirmName);

    KeyResponse updateKeyQuota(UUID keyId, Long limit, Long cap);
}
