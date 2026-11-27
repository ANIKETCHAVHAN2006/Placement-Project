package com.pccoe.placement.repo;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    boolean existsByRole(com.pccoe.placement.model.Enums.Role role);
    Optional<User> findByUsernameIgnoreCase(String username);
    List<User> findByRole(Enums.Role role);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByGoogleSub(String googleSub);
    Optional<User> findByStudentId(Long studentId);
}
