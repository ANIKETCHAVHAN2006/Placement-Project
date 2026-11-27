package com.pccoe.placement.repo;

import com.pccoe.placement.model.DataImport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DataImportRepository extends JpaRepository<DataImport, Long> {
    List<DataImport> findTop50ByOrderByCreatedAtDesc();
}
