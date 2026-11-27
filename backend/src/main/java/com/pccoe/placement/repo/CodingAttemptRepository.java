package com.pccoe.placement.repo;

import com.pccoe.placement.model.CodingAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CodingAttemptRepository extends JpaRepository<CodingAttempt, Long> {
    Optional<CodingAttempt> findByTestIdAndStudentId(Long testId, Long studentId);
    List<CodingAttempt> findByTestId(Long testId);
    List<CodingAttempt> findByStudentId(Long studentId);
}
