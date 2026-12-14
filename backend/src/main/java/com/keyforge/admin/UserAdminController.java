package com.keyforge.admin;

import com.keyforge.admin.dto.BanRequest;
import com.keyforge.admin.dto.CreateStaffRequest;
import com.keyforge.admin.dto.UserQuotaRequest;
import com.keyforge.auth.dto.UserView;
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
    public PageResponse<UserView> list(@RequestParam(required = false) String role,
                                       @RequestParam(required = false) String state,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return service.list(role, state, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserView create(@Valid @RequestBody CreateStaffRequest request) {
        return service.createStaff(request);
    }

    @PostMapping("/{id}/ban")
    public UserView ban(@PathVariable UUID id, @Valid @RequestBody BanRequest request) {
        return service.ban(id, request.reason());
    }

    @PostMapping("/{id}/unban")
    public UserView unban(@PathVariable UUID id) {
        return service.unban(id);
    }

    @PatchMapping("/{id}/quota")
    public UserView setQuota(@PathVariable UUID id, @Valid @RequestBody UserQuotaRequest request) {
        return service.setQuota(id, request.limit());
    }
}
