package com.airplane.repo;

import com.airplane.model.Role;
import com.airplane.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByRoleOrderByFullName(Role role);
    List<User> findAllByOrderByCreatedAtDesc();
}
