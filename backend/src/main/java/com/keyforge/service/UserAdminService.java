/**
 * 管理员用户管理服务接口。
 */
package com.keyforge.service;

import com.keyforge.common.PageResponse;
import com.keyforge.pojo.request.CreateStaffRequest;
import com.keyforge.pojo.vo.UserVO;
import java.util.UUID;

public interface UserAdminService {

    PageResponse<UserVO> list(String role, String state, int page, int size);

    UserVO createStaff(CreateStaffRequest request);

    UserVO ban(UUID userId, String reason);

    UserVO unban(UUID userId);

    UserVO setQuota(UUID userId, long limit);
}
