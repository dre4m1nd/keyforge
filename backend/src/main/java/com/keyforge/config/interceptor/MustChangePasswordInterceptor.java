/**
 * 强制改密拦截器：用户存在未完成的强制改密标记时拒绝访问业务接口。
 */
package com.keyforge.config.interceptor;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.keyforge.common.exception.ApiException;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.pojo.enums.ErrorCodeEnum;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class MustChangePasswordInterceptor implements HandlerInterceptor {

    private final UserMapper userMapper;

    public MustChangePasswordInterceptor(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String loginId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsString();
        UserDO user = userMapper.getById(UUID.fromString(loginId));
        if (user == null) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        if (user.isMustChangePassword()) {
            throw new ApiException(ErrorCodeEnum.PASSWORD_CHANGE_REQUIRED,
                    "password change required before using the service");
        }
        return true;
    }
}
