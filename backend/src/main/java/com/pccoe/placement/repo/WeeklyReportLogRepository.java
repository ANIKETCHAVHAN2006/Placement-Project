package com.pccoe.placement.repo;

import com.pccoe.placement.model.WeeklyReportLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface WeeklyReportLogRepository extends JpaRepository<WeeklyReportLog, Long> {
    boolean existsByWeekStartAndContactIdAndOkTrueAndManualFalse(LocalDate weekStart, Long contactId);
    List<WeeklyReportLog> findTop50ByOrderBySentAtDesc();
}
