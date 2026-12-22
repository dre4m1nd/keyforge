/**
 * 接入应用凭证认证与授权查询服务接口。
 */
package com.keyforge.service;

import com.keyforge.common.Actor;
import java.util.Set;
import java.util.UUID;

public interface AppAccessService {

    Actor authenticate(String token);

    Set<String> grantPermissions(UUID appId, UUID keyId);
}
