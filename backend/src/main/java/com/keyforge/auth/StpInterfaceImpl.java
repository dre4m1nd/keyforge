package com.keyforge.auth;

import cn.dev33.satoken.stp.StpInterface;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class StpInterfaceImpl implements StpInterface {

    private final UserMapper userMapper;

    public StpInterfaceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return List.of();
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        UserRow row = userMapper.findById(UUID.fromString(String.valueOf(loginId)));
        if (row == null || !"ACTIVE".equals(row.getState())) {
            return List.of();
        }
        return List.of(row.getRole());
    }
}
