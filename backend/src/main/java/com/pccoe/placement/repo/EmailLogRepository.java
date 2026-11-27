package com.pccoe.placement.repo;

import com.pccoe.placement.model.EmailLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface EmailLogRepository extends JpaRepository<EmailLog, Long> {
    List<EmailLog> findBySentAtAfter(LocalDateTime after);

    @Modifying
    @Transactional
    @Query("delete from EmailLog e where e.sentAt < :before")
    int deleteOlderThan(LocalDateTime before);
}
