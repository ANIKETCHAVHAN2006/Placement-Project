package com.pccoe.placement.repo;

import com.pccoe.placement.model.InterviewExperience;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterviewExperienceRepository extends JpaRepository<InterviewExperience, Long> {
    List<InterviewExperience> findByStatusOrderByCreatedAtDesc(String status);
    List<InterviewExperience> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    List<InterviewExperience> findAllByOrderByCreatedAtDesc();
}
