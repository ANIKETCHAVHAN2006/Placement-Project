package com.pccoe.placement.repo;

import com.pccoe.placement.model.RecruiterEnquiry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface RecruiterEnquiryRepository extends JpaRepository<RecruiterEnquiry, Long> {
    List<RecruiterEnquiry> findAllByOrderByCreatedAtDesc();
    long countByIpAndCreatedAtAfter(String ip, LocalDateTime after);
}
