package com.pccoe.placement.repo;

import com.pccoe.placement.model.Referral;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReferralRepository extends JpaRepository<Referral, Long> {
    List<Referral> findByStatusOrderByCreatedAtDesc(String status);
    List<Referral> findByAlumnusStudentIdOrderByCreatedAtDesc(Long id);
    List<Referral> findAllByOrderByCreatedAtDesc();
}
