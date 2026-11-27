package com.pccoe.placement.repo;

import com.pccoe.placement.model.Placement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlacementRepository extends JpaRepository<Placement, Long> {
    List<Placement> findByImportBatchId(Long importBatchId);
    boolean existsByStudent_Id(Long studentId);
    List<Placement> findByStudent_IdOrderByCreatedAtDesc(Long studentId);
    List<Placement> findByCompanyIdOrderByPlacementYearDesc(Long companyId);
    List<Placement> findAllByOrderByCreatedAtDesc();
    List<Placement> findByShowInGalleryTrueOrderByCreatedAtDesc();
    boolean existsByPrnIgnoreCaseAndCompanyNameIgnoreCaseAndRoleIgnoreCase(String prn, String companyName, String role);
}
