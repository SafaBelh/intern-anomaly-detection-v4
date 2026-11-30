package com.anomaly.detection.config;

import com.anomaly.detection.tenant.entity.Tenant;
import com.anomaly.detection.auth.enums.Role;
import com.anomaly.detection.tenant.repository.TenantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.password}")
    private String adminPassword;

    public DataInitializer(TenantRepository tenantRepository, PasswordEncoder passwordEncoder) {
        this.tenantRepository = tenantRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {

        if (adminPassword == null || adminPassword.isBlank()) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD is not configured. Set it in .env (see .env.example) before starting the app.");
        }

        try {
            if (!tenantRepository.existsByUsername("admin")) {
                log.info("Initializing seed data...");

                Tenant admin = new Tenant();
                admin.setName("Administrateur");
                admin.setEmail("admin@anomaly-detection.local");
                admin.setUsername("admin");
                admin.setPasswordHash(passwordEncoder.encode(adminPassword));
                admin.setRole(Role.ADMIN);
                admin.setActive(true);
                admin.setAutomationEnabled(true);
                admin = tenantRepository.save(admin);

                log.info("Admin tenant created with ID: {}, username=admin", admin.getId());
            } else {
                log.info("Admin tenant already exists — skipping creation.");
            }

            log.info("Seed data initialization complete.");
        } catch (Exception e) {
            log.error("Could not initialize seed data: {}", e.getMessage(), e);
        }
    }
}
