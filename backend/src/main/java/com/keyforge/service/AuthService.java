/**
 * 认证与账户会话服务接口。
 */
package com.keyforge.service;

import com.keyforge.pojo.request.ChangePasswordRequest;
import com.keyforge.pojo.response.LoginResponse;
import com.keyforge.pojo.request.RegisterRequest;
import com.keyforge.pojo.vo.UserVO;

public interface AuthService {

    UserVO register(RegisterRequest request);

    LoginResponse login(String username, String password);

    void changePassword(ChangePasswordRequest request);

    void logout();
}
