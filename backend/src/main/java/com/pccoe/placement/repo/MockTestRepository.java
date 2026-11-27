package com.pccoe.placement.repo;

import com.pccoe.placement.model.MockTest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MockTestRepository extends JpaRepository<MockTest, Long> {
    List<MockTest> findAllByOrderByCreatedAtDesc();
    List<MockTest> findByPublishedTrueOrderByCreatedAtDesc();
}
