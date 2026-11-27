package com.pccoe.placement.repo;

import com.pccoe.placement.model.Debarment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DebarmentRepository extends JpaRepository<Debarment, Long> {
    List<Debarment> findByStudent_IdOrderByCreatedAtDesc(Long studentId);
    List<Debarment> findAllByOrderByCreatedAtDesc();
}
