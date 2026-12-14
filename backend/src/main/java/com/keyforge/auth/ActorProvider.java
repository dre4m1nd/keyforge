package com.keyforge.auth;

import com.keyforge.common.Actor;
import com.keyforge.common.ApiException;
import com.keyforge.common.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ActorProvider {

    private final UserMapper userMapper;
    private final Clock clock;

    public ActorProvider(UserMapper userMapper, Clock clock) {
        this.userMapper = userMapper;
        this.clock = clock;
    }

    public Actor current() {
        String loginId = cn.dev33.satoken.stp.StpUtil.getLoginIdAsString();
        UserRow row = userMapper.findById(UUID.fromString(loginId));
        if (row == null) {
            return Actor.system();
        }
        return new Actor(row.getId(), row.getUsername(), row.getRole());
    }

    public UserRow currentUser() {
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
