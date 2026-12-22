/**
 * Sa-Token 角色提供器：从用户表读取当前会话用户的角色。
 */
package com.keyforge.security;

import cn.dev33.satoken.stp.StpInterface;
import com.keyforge.pojo.entity.UserRow;
import com.keyforge.mapper.UserMapper;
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
