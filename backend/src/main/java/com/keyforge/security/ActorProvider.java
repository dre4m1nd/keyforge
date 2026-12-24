/**
 * 当前请求主体解析组件：优先读取应用凭证写入的线程上下文，否则读取 Sa-Token 会话用户。
 */
package com.keyforge.security;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.keyforge.common.Actor;
import com.keyforge.common.exception.ApiException;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserDO;
import com.keyforge.pojo.enums.ErrorCodeEnum;

@Component
public class ActorProvider {

    private static final ThreadLocal<Actor> REQUEST_ACTOR = new ThreadLocal<>();

    private final UserMapper userMapper;
    private final Clock clock;

    public ActorProvider(UserMapper userMapper, Clock clock) {
        this.userMapper = userMapper;
        this.clock = clock;
    }

    public static void setRequestActor(Actor actor) {
        REQUEST_ACTOR.set(actor);
    }

    public static void clearRequestActor() {
        REQUEST_ACTOR.remove();
    }

    public Actor getCurrentActor() {
        Actor appActor = REQUEST_ACTOR.get();
        if (appActor != null) {
            return appActor;
        }
        String loginId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsString();
        UserDO row = userMapper.getById(UUID.fromString(loginId));
        if (row == null) {
            return Actor.createSystemActor();
        }
        return new Actor(row.getId(), row.getUsername(), row.getRole());
    }

    public UserDO getCurrentUser() {
        if (REQUEST_ACTOR.get() != null) {
            throw new ApiException(ErrorCodeEnum.FORBIDDEN_ROLE,
                    "app credentials cannot access console endpoints");
        }
        String loginId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsString();
        UserDO row = userMapper.getById(UUID.fromString(loginId));
        if (row == null) {
            throw new ApiException(ErrorCodeEnum.INVALID_TOKEN);
        }
        return row;
    }

    public Clock getClock() {
        return clock;
    }

    public Instant getCurrentTime() {
        return Instant.now(clock);
    }
}
