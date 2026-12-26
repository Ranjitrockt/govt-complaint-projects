package com.complaintSystem.repo;

import com.complaintSystem.model.Role;
import com.complaintSystem.model.User;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    Optional<User> findByMobileNumber(String mobile);

    boolean existsByRole(Role role);

    List<User> findByRoleOrderById(Role role);

    List<User> findByDepartmentIdAndDistrictIgnoreCaseAndRoleOrderById(
            Long department, String district, Role role);
}
