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
@RequestMapping({"/api/v1/admin/users", "/admin/users"})
@SaCheckRole("ADMIN")
public class UserAdminController {

    private final UserAdminService service;

    public UserAdminController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<UserVO> list(@RequestParam(required = false) String role,
                                       @RequestParam(required = false) String state,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return service.list(role, state, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserVO create(@Valid @RequestBody CreateStaffRequest request) {
        return service.createStaff(request);
    }

    @PostMapping("/{id}/ban")
    public UserVO ban(@PathVariable UUID id, @Valid @RequestBody BanRequest request) {
        return service.ban(id, request.reason());
    }

    @PostMapping("/{id}/unban")
    public UserVO unban(@PathVariable UUID id) {
        return service.unban(id);
    }

    @PatchMapping("/{id}/quota")
    public UserVO setQuota(@PathVariable UUID id, @Valid @RequestBody UserQuotaRequest request) {
        return service.setQuota(id, request.limit());
    }
}
