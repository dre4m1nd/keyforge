/**
 * 启动初始化组件：确保 KEK 存在，并按配置创建管理员与种子账号。
 */
package com.keyforge.config;

import com.keyforge.security.PasswordHasher;
import com.keyforge.config.properties.KeyForgeProperties;
import com.keyforge.mapper.UserMapper;
import com.keyforge.pojo.entity.UserDO;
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
        keyHierarchyService.ensureKeyEncryptionKey();
        if (userMapper.countByRole("ADMIN") == 0) {
            if (properties.bootstrapAdminPassword() == null || properties.bootstrapAdminPassword().isBlank()) {
                throw new IllegalStateException("KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD is required for the first startup");
            }
            PasswordHasher.validatePasswordPolicy(properties.bootstrapAdminUsername(),
                    properties.bootstrapAdminPassword());
            createUser(properties.bootstrapAdminUsername(), properties.bootstrapAdminPassword(), "ADMIN");
        }
        createSeedUser(properties.seedUserUsername(), properties.seedUserPassword(), "USER");
        createSeedUser(properties.seedAuditorUsername(), properties.seedAuditorPassword(), "AUDITOR");
    }

    private void createSeedUser(String username, String password, String role) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return;
        }
        if (userMapper.getByUsername(username) != null) {
            return;
        }
        PasswordHasher.validatePasswordPolicy(username, password);
        createUser(username, password, role);
    }

    private void createUser(String username, String password, String role) {
        Instant now = Instant.now(clock);
        UserDO user = new UserDO();
        user.setId(UUID.randomUUID());
        user.setUsername(username);
        user.setPasswordHash(passwordHasher.hashPassword(password));
        user.setRole(role);
        user.setState("ACTIVE");
        user.setMustChangePassword(false);
        user.setFailedAttempts(0);
        user.setQuotaLimit(properties.defaultUserQuota());
        user.setQuotaUsed(0);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insertUser(user);
        log.info("seed account created username={} role={}", username, role);
    }
}
