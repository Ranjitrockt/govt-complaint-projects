package com.complaintSystem.api;

import com.complaintSystem.api.Api.*;
import com.complaintSystem.model.Department;
import com.complaintSystem.repo.DepartmentRepository;
import com.complaintSystem.service.Accounts;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AccountController {
    private final Accounts accounts;
    private final DepartmentRepository departments;
    private final Environment env;

    @GetMapping("/info")
    public Map<String, Boolean> info() {
        return Map.of("demo", env.matchesProfiles("demo & !prod"));
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Profile register(@Valid @RequestBody Registration account) {
        return accounts.register(account);
    }

    @PostMapping("/auth/login")
    public Session login(@Valid @RequestBody Login credentials) {
        return accounts.login(credentials);
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearer")
    public Profile me() {
        return accounts.me();
    }

    @GetMapping("/departments")
    @SecurityRequirement(name = "bearer")
    public List<Department> list() {
        return departments.findAll();
    }

    @PostMapping("/departments")
    @SecurityRequirement(name = "bearer")
    @ResponseStatus(HttpStatus.CREATED)
    public Department department(@Valid @RequestBody DepartmentInput body) {
        return accounts.addDepartment(body);
    }

    @PostMapping("/staff")
    @SecurityRequirement(name = "bearer")
    @ResponseStatus(HttpStatus.CREATED)
    public Profile staff(@Valid @RequestBody Staff request) {
        return accounts.staff(request);
    }

    @GetMapping("/staff")
    @SecurityRequirement(name = "bearer")
    public List<Profile> staff() {
        return accounts.staffList();
    }
}
