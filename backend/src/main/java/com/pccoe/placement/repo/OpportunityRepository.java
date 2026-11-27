package com.pccoe.placement.repo;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Opportunity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface OpportunityRepository extends JpaRepository<Opportunity, Long> {
    List<Opportunity> findByStatusOrderByRegistrationDeadlineAsc(Enums.OpportunityStatus status);
    List<Opportunity> findByStatusInOrderByCreatedAtDesc(Collection<Enums.OpportunityStatus> statuses);
    List<Opportunity> findByCompanyIdOrderByCreatedAtDesc(Long companyId);
    List<Opportunity> findByStatusAndPublishAtBefore(Enums.OpportunityStatus status, LocalDateTime time);
    List<Opportunity> findByStatusAndRegistrationDeadlineBefore(Enums.OpportunityStatus status, LocalDateTime time);
    List<Opportunity> findAllByOrderByCreatedAtDesc();
}
