package com.pccoe.placement.repo;

import com.pccoe.placement.model.InterviewPanel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterviewPanelRepository extends JpaRepository<InterviewPanel, Long> {
    List<InterviewPanel> findByOpportunityIdOrderByNameAsc(Long opportunityId);
}
