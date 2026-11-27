package com.pccoe.placement.repo;

import com.pccoe.placement.model.TrainingSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainingSessionRepository extends JpaRepository<TrainingSession, Long> {
    List<TrainingSession> findAllByOrderByStartsAtDesc();
}
