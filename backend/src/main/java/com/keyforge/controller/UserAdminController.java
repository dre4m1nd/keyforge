/**
 * 管理员用户接口：用户查询、创建审计员、封禁/解封与额度调整。
 */
package com.keyforge.controller;

import com.keyforge.pojo.request.BanRequest;
import com.keyforge.service.UserAdminService;
import com.keyforge.pojo.request.CreateStaffRequest;
import com.keyforge.pojo.request.UserQuotaRequest;
import com.keyforge.pojo.vo.UserVO;
import com.keyforge.common.PageResponse;
import cn.dev33.satoken.annotation.SaCheckRole;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@SaCheckRole("ADMIN")
public class UserAdminController {

    private final UserAdminService service;

    public UserAdminController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<UserVO> listUsers(@RequestParam(required = false) String role,
                                       @RequestParam(required = false) String state,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return service.listUsers(role, state, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserVO createStaffUser(@Valid @RequestBody CreateStaffRequest request) {
        return service.createStaffUser(request);
    }

    @PostMapping("/{id}/ban")
    public UserVO banUser(@PathVariable UUID id, @Valid @RequestBody BanRequest request) {
        return service.banUser(id, request.reason());
    }

    @PostMapping("/{id}/unban")
    public UserVO unbanUser(@PathVariable UUID id) {
        return service.unbanUser(id);
    }

    @PatchMapping("/{id}/quota")
    public UserVO updateUserQuota(@PathVariable UUID id, @Valid @RequestBody UserQuotaRequest request) {
        return service.updateUserQuota(id, request.limit());
    }
}
