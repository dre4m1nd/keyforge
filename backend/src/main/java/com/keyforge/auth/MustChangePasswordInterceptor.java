package com.keyforge.auth;

import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class MustChangePasswordInterceptor implements HandlerInterceptor {

    private final UserMapper userMapper;

    public MustChangePasswordInterceptor(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String loginId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsString();
        UserRow user = userMapper.findById(UUID.fromString(loginId));
        if (user == null) {
            throw new ApiException(ErrorCode.INVALID_TOKEN);
        }
        if (user.isMustChangePassword()) {
            throw new ApiException(ErrorCode.PASSWORD_CHANGE_REQUIRED,
                    "password change required before using the service");
        }
        return true;
    }
}
