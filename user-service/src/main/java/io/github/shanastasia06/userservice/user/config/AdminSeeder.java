package io.github.shanastasia06.userservice.user.config;

import io.github.shanastasia06.userservice.user.model.Role;
import io.github.shanastasia06.userservice.user.model.User;
import io.github.shanastasia06.userservice.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AdminSeeder implements ApplicationRunner {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public AdminSeeder(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       @Value("${app.admin.email:}") String email,
                       @Value("${app.admin.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(@NonNull ApplicationArguments args) {
        // skip if not configured
        if (email.isBlank() || password.isBlank()) {
            log.info("Admin seeding skipped: app.admin.email and/or app.admin.password not set");
            return;
        }

        String normalizedEmail = email.trim().toLowerCase();

        // idempotency: do nothing if user already exists
        if (userRepository.existsByEmail(normalizedEmail)) {
            log.info("Admin seeding skipped: user {} already exists", normalizedEmail);
            return;
        }

        // crate
        User admin = new User();
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);

        try {
            userRepository.save(admin);
            log.info("Admin user created: {}", normalizedEmail);
        } catch (DataIntegrityViolationException e) {
            // if another instance seeds it between check and save
            log.info("Admin seeding skipped: user {} was created concurrently", normalizedEmail);
        }
    }
}
