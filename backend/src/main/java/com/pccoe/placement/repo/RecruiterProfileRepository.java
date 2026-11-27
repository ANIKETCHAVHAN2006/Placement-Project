package com.pccoe.placement.repo;

import com.pccoe.placement.model.RecruiterProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RecruiterProfileRepository extends JpaRepository<RecruiterProfile, Long> {
    Optional<RecruiterProfile> findByUserId(Long userId);
    Optional<RecruiterProfile> findByEmailIgnoreCase(String email);
    List<RecruiterProfile> findAllByOrderByCreatedAtDesc();
    List<RecruiterProfile> findByCompanyId(Long companyId);
}
