package com.pccoe.placement.repo;

import com.pccoe.placement.model.DriveFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DriveFeedbackRepository extends JpaRepository<DriveFeedback, Long> {
    Optional<DriveFeedback> findByOpportunityId(Long opportunityId);
    Optional<DriveFeedback> findByTokenHash(String tokenHash);
    List<DriveFeedback> findBySubmittedAtIsNotNullOrderBySubmittedAtDesc();
    List<DriveFeedback> findBySubmittedAtIsNullAndRequestedAtIsNotNull();
    List<DriveFeedback> findByQuoteApprovedTrueOrderBySubmittedAtDesc();
}
