package com.pccoe.placement.repo;

import com.pccoe.placement.model.CodingSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface CodingSubmissionRepository extends JpaRepository<CodingSubmission, Long> {
    List<CodingSubmission> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    List<CodingSubmission> findTop20ByStudentIdAndProblemIdOrderByCreatedAtDesc(Long studentId, Long problemId);
    List<CodingSubmission> findByAttemptId(Long attemptId);
    List<CodingSubmission> findByAttemptIdIn(List<Long> attemptIds);
    long countByStudentIdAndCreatedAtAfter(Long studentId, LocalDateTime after);
}
