package com.pccoe.placement.repo;

import com.pccoe.placement.model.DriveVisit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DriveVisitRepository extends JpaRepository<DriveVisit, Long> {
    Optional<DriveVisit> findByOpportunityId(Long opportunityId);
}
