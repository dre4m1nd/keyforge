/**
 * 密钥生命周期与额度管理服务接口。
 */
package com.keyforge.service;

import com.keyforge.common.PageResponse;
import com.keyforge.pojo.request.CreateKeyRequest;
import com.keyforge.pojo.response.KeyResponse;
import com.keyforge.pojo.vo.KeyVersionVO;
import com.keyforge.pojo.vo.KeyVO;
import java.util.List;
import java.util.UUID;

public interface KeyLifecycleService {

    KeyResponse create(CreateKeyRequest request);

    PageResponse<KeyVO> list(String state, String type, UUID ownerId, int page, int size);

    List<KeyVersionVO> versions(UUID keyId);

    KeyResponse rotate(UUID keyId);

    KeyResponse rollback(UUID keyId, int version, String reason);

    KeyResponse revoke(UUID keyId, String reason);

    KeyResponse destroy(UUID keyId, String reason, String confirmName);

    KeyResponse updateQuota(UUID keyId, Long limit, Long cap);
}
