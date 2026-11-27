package com.pccoe.placement.repo;

import com.pccoe.placement.model.CodingTest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CodingTestRepository extends JpaRepository<CodingTest, Long> {
    List<CodingTest> findAllByOrderByOpensAtDesc();
}
