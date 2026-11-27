package com.pccoe.placement.repo;

import com.pccoe.placement.model.ReminderLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderLogRepository extends JpaRepository<ReminderLog, Long> {
    boolean existsByOpportunityIdAndStudentIdAndWindowKey(Long opportunityId, Long studentId, String windowKey);
}
