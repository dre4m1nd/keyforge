/**
 * 当前请求主体解析组件：优先读取应用凭证写入的线程上下文，否则读取 Sa-Token 会话用户。
 */
package com.keyforge.security;

import com.keyforge.common.Actor;
import com.keyforge.pojo.entity.UserRow;
import com.keyforge.mapper.UserMapper;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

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

    public Actor current() {
        Actor appActor = REQUEST_ACTOR.get();
        if (appActor != null) {
            return appActor;
        }
        String loginId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsString();
        UserRow row = userMapper.findById(UUID.fromString(loginId));
        if (row == null) {
            return Actor.system();
        }
        return new Actor(row.getId(), row.getUsername(), row.getRole());
    }

    public UserRow currentUser() {
        if (REQUEST_ACTOR.get() != null) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE,
                    "app credentials cannot access console endpoints");
        }
        String loginId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsString();
        UserRow row = userMapper.findById(UUID.fromString(loginId));
        if (row == null) {
            throw new ApiException(ErrorCode.INVALID_TOKEN);
        }
        return row;
    }

    public Clock clock() {
        return clock;
    }

    public Instant now() {
        return Instant.now(clock);
    }
}
