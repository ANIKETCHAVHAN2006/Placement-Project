package com.pccoe.placement.repo;

import com.pccoe.placement.model.DataRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DataRequestRepository extends JpaRepository<DataRequest, Long> {
    List<DataRequest> findAllByOrderByCreatedAtDesc();
    List<DataRequest> findByStudentIdOrderByCreatedAtDesc(Long studentId);
}
