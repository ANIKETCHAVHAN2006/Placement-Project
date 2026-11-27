package com.pccoe.placement.repo;

import com.pccoe.placement.model.MockAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MockAttemptRepository extends JpaRepository<MockAttempt, Long> {
    List<MockAttempt> findByStudentIdOrderByStartedAtDesc(Long studentId);
    List<MockAttempt> findByTestId(Long testId);
}
