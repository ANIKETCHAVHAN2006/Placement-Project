package com.pccoe.placement.repo;

import com.pccoe.placement.model.InterviewSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterviewSlotRepository extends JpaRepository<InterviewSlot, Long> {
    List<InterviewSlot> findByOpportunityIdOrderByStartsAtAsc(Long opportunityId);
}
