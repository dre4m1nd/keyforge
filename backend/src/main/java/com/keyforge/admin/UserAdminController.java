package com.keyforge.admin;

import com.keyforge.admin.dto.CreateUserRequest;
import com.keyforge.admin.dto.CreateUserResponse;
import com.keyforge.admin.dto.PatchUserRequest;
import com.keyforge.admin.dto.ResetPasswordRequest;
import com.keyforge.admin.dto.UserResponse;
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

    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping
    public PageResponse<UserView> list(@RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return userAdminService.list(page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateUserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return new CreateUserResponse(userAdminService.create(request));
    }

    @PatchMapping("/{id}")
    public UserResponse patch(@PathVariable UUID id, @RequestBody PatchUserRequest request) {
        return new UserResponse(userAdminService.patch(id, request));
    }

    @PostMapping("/{id}/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest request) {
        userAdminService.resetPassword(id, request.newPassword());
    }
}
