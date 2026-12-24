/**
 * 管理员用户管理服务接口。
 */
package com.keyforge.service;

import java.util.UUID;

import com.keyforge.common.PageResponse;
import com.keyforge.pojo.request.CreateStaffRequest;
import com.keyforge.pojo.vo.UserVO;

public interface UserAdminService {

    PageResponse<UserVO> listUsers(String role, String state, int page, int size);

    UserVO createStaffUser(CreateStaffRequest request);

    UserVO banUser(UUID userId, String reason);

    UserVO unbanUser(UUID userId);

    UserVO updateUserQuota(UUID userId, long limit);
}
