/**
 * 登录响应，包含会话 Token 与用户 VO。
 */
package com.keyforge.pojo.response;

import com.keyforge.pojo.vo.UserVO;

public record LoginResponse(String token, String tokenType, long expiresIn, UserVO user) {
}
