/**
 * 认证接口：注册、登录、修改口令与登出。
 */
package com.keyforge.controller;

import com.keyforge.pojo.request.ChangePasswordRequest;
import com.keyforge.service.AuthService;
import com.keyforge.pojo.request.LoginRequest;
import com.keyforge.pojo.response.LoginResponse;
import com.keyforge.pojo.request.RegisterRequest;
import com.keyforge.pojo.vo.UserVO;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserVO registerUser(@Valid @RequestBody RegisterRequest request) {
        return authService.registerUser(request);
    }

    @PostMapping("/login")
    public LoginResponse loginUser(@Valid @RequestBody LoginRequest request) {
        return authService.loginUser(request.username(), request.password());
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeUserPassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changeUserPassword(request);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutUser() {
        authService.logoutUser();
    }
}
