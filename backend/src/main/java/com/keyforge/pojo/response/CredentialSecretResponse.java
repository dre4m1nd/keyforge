/**
 * 生成凭证响应，包含凭证 VO 与仅返回一次的完整 Token。
 */
package com.keyforge.pojo.response;

import com.keyforge.pojo.vo.CredentialVO;

public record CredentialSecretResponse(CredentialVO credential, String token) {
}
