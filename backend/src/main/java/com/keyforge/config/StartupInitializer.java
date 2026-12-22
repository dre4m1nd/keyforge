/**
 * 启动初始化组件：确保 KEK 存在，并按配置创建管理员与种子账号。
 */
package com.keyforge.config;

import com.keyforge.security.PasswordHasher;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserRow;
import com.keyforge.service.KeyHierarchyService;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class StartupInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupInitializer.class);

    private final KeyHierarchyService keyHierarchyService;
    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;
    private final KeyForgeProperties properties;
    private final Clock clock;

    public StartupInitializer(KeyHierarchyService keyHierarchyService, UserMapper userMapper,
                              PasswordHasher passwordHasher, KeyForgeProperties properties, Clock clock) {
        this.keyHierarchyService = keyHierarchyService;
        this.userMapper = userMapper;
        this.passwordHasher = passwordHasher;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        keyHierarchyService.ensureKek();
        if (userMapper.countByRole("ADMIN") == 0) {
            if (properties.bootstrapAdminPassword() == null || properties.bootstrapAdminPassword().isBlank()) {
                throw new IllegalStateException("KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD is required for the first startup");
            }
            PasswordHasher.validatePolicy(properties.bootstrapAdminUsername(),
                    properties.bootstrapAdminPassword());
            create(properties.bootstrapAdminUsername(), properties.bootstrapAdminPassword(), "ADMIN");
        }
        seed(properties.seedUserUsername(), properties.seedUserPassword(), "USER");
        seed(properties.seedAuditorUsername(), properties.seedAuditorPassword(), "AUDITOR");
    }

    private void seed(String username, String password, String role) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return;
        }
        if (userMapper.findByUsername(username) != null) {
            return;
        }
        PasswordHasher.validatePolicy(username, password);
        create(username, password, role);
    }

    private void create(String username, String password, String role) {
        Instant now = Instant.now(clock);
        UserRow user = new UserRow();
        user.setId(UUID.randomUUID());
        user.setUsername(username);
        user.setPasswordHash(passwordHasher.hash(password));
        user.setRole(role);
        user.setState("ACTIVE");
        user.setMustChangePassword(false);
        user.setFailedAttempts(0);
        user.setQuotaLimit(properties.defaultUserQuota());
        user.setQuotaUsed(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
        log.info("seed account created username={} role={}", username, role);
    }
}
