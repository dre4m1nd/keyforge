package com.keyforge.config;

import com.keyforge.audit.AuditService;
import com.keyforge.auth.PasswordHasher;
import com.keyforge.auth.UserMapper;
import com.keyforge.auth.UserRow;
import com.keyforge.keymgmt.KeyHierarchyService;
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

    private final AuditService auditService;
    private final KeyHierarchyService keyHierarchyService;
    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;
    private final KeyForgeProperties properties;
    private final Clock clock;

    public StartupInitializer(AuditService auditService, KeyHierarchyService keyHierarchyService,
                              UserMapper userMapper, PasswordHasher passwordHasher,
                              KeyForgeProperties properties, Clock clock) {
        this.auditService = auditService;
        this.keyHierarchyService = keyHierarchyService;
        this.userMapper = userMapper;
        this.passwordHasher = passwordHasher;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        auditService.verifyTail();
        keyHierarchyService.ensureKek();
        if (userMapper.countByRole("ADMIN") == 0) {
            if (properties.bootstrapAdminPassword() == null || properties.bootstrapAdminPassword().isBlank()) {
                throw new IllegalStateException("KEYFORGE_BOOTSTRAP_ADMIN_PASSWORD is required for the first startup");
            }
            PasswordHasher.validatePolicy(properties.bootstrapAdminUsername(),
                    properties.bootstrapAdminPassword());
            Instant now = Instant.now(clock);
            UserRow admin = new UserRow();
            admin.setId(UUID.randomUUID());
            admin.setUsername(properties.bootstrapAdminUsername());
            admin.setPasswordHash(passwordHasher.hash(properties.bootstrapAdminPassword()));
            admin.setRole("ADMIN");
            admin.setState("ACTIVE");
            admin.setMustChangePassword(true);
            admin.setFailedAttempts(0);
            admin.setCreatedAt(now);
            admin.setUpdatedAt(now);
            userMapper.insert(admin);
            log.info("bootstrap administrator created username={}", admin.getUsername());
        }
    }
}
