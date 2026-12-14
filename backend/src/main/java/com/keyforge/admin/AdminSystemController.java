package com.keyforge.admin;

import java.util.Map;
import cn.dev33.satoken.annotation.SaCheckRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/admin", "/admin"})
@SaCheckRole("ADMIN")
public class AdminSystemController {

    private final UserAdminService userAdminService;

    public AdminSystemController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping("/system")
    public Map<String, Object> system() {
        return userAdminService.system();
    }
}
