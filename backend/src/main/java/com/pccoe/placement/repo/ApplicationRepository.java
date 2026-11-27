package com.pccoe.placement.repo;

import com.pccoe.placement.model.Application;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long> {
    boolean existsByStudent_Id(Long studentId);
    List<Application> findByStudentIdOrderByAppliedAtDesc(Long studentId);
    List<Application> findByOpportunityIdOrderByAppliedAtAsc(Long opportunityId);
    Optional<Application> findByStudentIdAndOpportunityId(Long studentId, Long opportunityId);
    boolean existsByStudentIdAndOpportunityId(Long studentId, Long opportunityId);
    long countByOpportunityId(Long opportunityId);
    List<Application> findByResumeId(Long resumeId);
}
