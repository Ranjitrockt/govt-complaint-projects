package com.complaintSystem.service;

import com.complaintSystem.api.Api.Registration;
import com.complaintSystem.model.*;
import com.complaintSystem.repo.*;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class Bootstrap implements ApplicationRunner {
    private final Environment environment;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final Accounts accounts;

    @Value("${app.admin-email}")
    private String email;

    @Value("${app.admin-password}")
    private String password;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (environment.matchesProfiles("demo & !prod")) {
            if (!"127.0.0.1".equals(environment.getProperty("server.address"))
                    || !environment
                            .getProperty("spring.datasource.url", "")
                            .startsWith("jdbc:h2:mem:"))
                throw new IllegalStateException(
                        "Demo must use localhost and an in-memory database.");
            if (users.count() > 0) return;
            sample("Citizen", Role.CITIZEN);
            sample("Officer", Role.OFFICER);
            sample("Senior", Role.SENIOR);
            sample("Admin", Role.ADMIN);
        } else if (!users.existsByRole(Role.ADMIN)) {
            if (!email.contains("@")
                    || password.isBlank()
                    || password.length() < 14
                    || password.length() > 64)
                throw new IllegalStateException(
                        "Set ADMIN_EMAIL and a 14-64 character ADMIN_PASSWORD for first start.");
            accounts.create(
                    new Registration("Administrator", email, null, password, "All"),
                    Role.ADMIN,
                    null);
        }
    }

    private void sample(String name, Role role) {
        var department =
                role == Role.OFFICER || role == Role.SENIOR
                        ? departments.findByCode("ROADS").orElseThrow()
                        : null;
        accounts.create(
                new Registration(
                        name,
                        name.toLowerCase(java.util.Locale.ROOT) + "@demo.test",
                        null,
                        "Demo-local-2026",
                        "Buxar"),
                role,
                department);
    }
}
