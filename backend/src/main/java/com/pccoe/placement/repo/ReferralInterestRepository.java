package com.pccoe.placement.repo;

import com.pccoe.placement.model.ReferralInterest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReferralInterestRepository extends JpaRepository<ReferralInterest, Long> {
    List<ReferralInterest> findByReferralIdOrderByCreatedAtAsc(Long referralId);
    Optional<ReferralInterest> findByReferralIdAndStudentId(Long referralId, Long studentId);
    List<ReferralInterest> findByStudentId(Long studentId);
}
