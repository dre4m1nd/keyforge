/**
 * 数据面鉴权拦截器：对密码运算接口校验应用凭证或用户会话。
 */
package com.keyforge.config.interceptor;

import cn.dev33.satoken.stp.StpUtil;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.pojo.enums.ErrorCodeEnum;
import com.keyforge.security.ActorProvider;
import com.keyforge.mapper.UserMapper;
import com.keyforge.service.AppAccessService;
import com.keyforge.common.Actor;
import com.keyforge.common.exception.ApiException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class DataPlaneAuthInterceptor implements HandlerInterceptor {

    private final AppAccessService appAccessService;
    private final UserMapper userMapper;

    public DataPlaneAuthInterceptor(AppAccessService appAccessService, UserMapper userMapper) {
        this.appAccessService = appAccessService;
        this.userMapper = userMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String authorization = request.getHeader("Authorization");
        String token = null;
        if (authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            token = authorization.substring(7).trim();
        }
        if (token != null && token.startsWith("kf_")) {
            Actor actor = appAccessService.authenticateApp(token);
            ActorProvider.setRequestActor(actor);
            return true;
        }
        StpUtil.checkLogin();
        UserDO user = userMapper.getById(UUID.fromString(StpUtil.getLoginIdAsString()));
        if (user == null) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        if (user.isMustChangePassword()) {
            throw new ApiException(ErrorCodeEnum.PASSWORD_CHANGE_REQUIRED,
                    "password change required before using the service");
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        ActorProvider.clearRequestActor();
    }
}
