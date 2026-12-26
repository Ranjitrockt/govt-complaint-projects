package com.complaintSystem.service;

import static org.springframework.http.HttpStatus.*;

import com.complaintSystem.SecurityConfig;
import com.complaintSystem.api.Api.*;
import com.complaintSystem.model.*;
import com.complaintSystem.repo.*;

import lombok.RequiredArgsConstructor;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.*;

@Service
@RequiredArgsConstructor
public class Accounts {
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final Clock clock;

    public User current(Role... allowed) {
        String subject = SecurityContextHolder.getContext().getAuthentication().getName();
        User user =
                users.findById(Long.valueOf(subject))
                        .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED));
        if (allowed.length > 0 && !Arrays.asList(allowed).contains(user.getRole())) {
            throw new ResponseStatusException(
                    FORBIDDEN, "This operation is not available for your role.");
        }
        return user;
    }

    @Transactional
    public Profile register(Registration request) {
        return Profile.of(create(request, Role.CITIZEN, null));
    }

    @Transactional
    public Profile staff(Staff request) {
        current(Role.ADMIN);
        if (request.role() != Role.OFFICER && request.role() != Role.SENIOR)
            throw new ResponseStatusException(BAD_REQUEST, "Choose OFFICER or SENIOR.");
        Department d =
                departments
                        .findById(request.departmentId())
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                NOT_FOUND, "Unknown department."));
        return Profile.of(create(request.account(), request.role(), d));
    }

    User create(Registration r, Role role, Department department) {
        if (r.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(BAD_REQUEST, "Password exceeds the 72-byte limit.");
        User u = new User();
        u.setEmail(r.email().strip().toLowerCase(Locale.ROOT));
        u.setMobileNumber(r.mobileNumber());
        u.setName(r.name().strip());
        u.setDistrict(r.district().strip());
        u.setDepartment(department);
        u.setRole(role);
        u.setPasswordHash(passwords.encode(r.password()));
        return users.saveAndFlush(u);
    }

    @Transactional(readOnly = true)
    public Session login(Login login) {
        String id = login.identifier().strip().toLowerCase(Locale.ROOT);
        User u =
                (id.contains("@") ? users.findByEmail(id) : users.findByMobileNumber(id))
                        .orElseThrow(Accounts::invalid);
        if (login.password().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(login.password(), u.getPasswordHash())) throw invalid();
        var now = clock.instant();
        var claims =
                JwtClaimsSet.builder()
                        .issuer(SecurityConfig.ISSUER)
                        .subject(u.getId().toString())
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(3600))
                        .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Session(
                tokens.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(),
                3600,
                Profile.of(u));
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(
                UNAUTHORIZED, "Invalid email, mobile number or password.");
    }

    @Transactional(readOnly = true)
    public Profile me() {
        return Profile.of(current());
    }

    @Transactional(readOnly = true)
    public List<Profile> staffList() {
        current(Role.ADMIN);
        return java.util.stream.Stream.of(Role.OFFICER, Role.SENIOR)
                .flatMap(role -> users.findByRoleOrderById(role).stream())
                .map(Profile::of)
                .toList();
    }

    @Transactional
    public Department addDepartment(DepartmentInput body) {
        current(Role.ADMIN);
        Department d = new Department();
        d.setCode(body.code());
        d.setName(body.name().strip());
        d.setDescription(body.description().strip());
        return departments.saveAndFlush(d);
    }
}
