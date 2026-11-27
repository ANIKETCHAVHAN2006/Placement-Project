package com.pccoe.placement.repo;

import com.pccoe.placement.model.EmailCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EmailCodeRepository extends JpaRepository<EmailCode, Long> {
    Optional<EmailCode> findFirstByStudentIdAndUsedFalseOrderByCreatedAtDesc(Long studentId);
    long countByStudentIdAndCreatedAtAfter(Long studentId, LocalDateTime after);
}
