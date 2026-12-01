package com.tracebox.inventory.auth;

import com.tracebox.inventory.common.enums.RoleName;
import com.tracebox.inventory.common.util.ValidationPatterns;
import com.tracebox.inventory.config.AdminBootstrapProperties;
import com.tracebox.inventory.role.Role;
import com.tracebox.inventory.role.RoleRepository;
import com.tracebox.inventory.user.User;
import com.tracebox.inventory.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Secure first-admin bootstrap. On startup, only if NO admin exists yet, creates one from the
 * ADMIN_EMAIL / ADMIN_PASSWORD environment variables. It never modifies an existing account,
 * never promotes an existing USER and never logs the password. Set ADMIN_BOOTSTRAP_ENABLED=false
 * (or remove the variables) after the first start.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AdminBootstrapProperties properties;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapRunner(AdminBootstrapProperties properties,
                                UserRepository userRepository,
                                RoleRepository roleRepository,
                                PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            log.info("Admin bootstrap disabled");
            return;
        }
        if (userRepository.existsByRole_RoleName(RoleName.ADMIN)) {
            log.info("An admin account already exists; bootstrap skipped");
            return;
        }
        String email = properties.email();
        String password = properties.password();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            log.warn("No admin exists and ADMIN_EMAIL / ADMIN_PASSWORD are not set: "
                    + "nobody will be able to use the admin APIs until they are provided");
            return;
        }
        if (!email.contains("@")) {
            throw new IllegalStateException("ADMIN_EMAIL is not a valid email address");
        }
        if (!password.matches(ValidationPatterns.PASSWORD)) {
            throw new IllegalStateException("ADMIN_PASSWORD is too weak: " + ValidationPatterns.PASSWORD_MESSAGE);
        }
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            log.warn("ADMIN_EMAIL already belongs to a non-admin account; refusing to promote it automatically");
            return;
        }
        Role adminRole = roleRepository.findByRoleName(RoleName.ADMIN)
                .orElseThrow(() -> new IllegalStateException("ADMIN role missing: Flyway seed did not run"));
        String name = (properties.name() == null || properties.name().isBlank())
                ? "System Admin" : properties.name().trim();
        userRepository.save(new User(adminRole, name, normalizedEmail, passwordEncoder.encode(password)));
        log.info("Initial admin account created for {}", normalizedEmail);
    }
}
