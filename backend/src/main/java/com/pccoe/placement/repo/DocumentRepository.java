package com.pccoe.placement.repo;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.StudentDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<StudentDocument, Long> {
    boolean existsByStudent_Id(Long studentId);
    List<StudentDocument> findByStudentIdOrderByUploadedAtDesc(Long studentId);
    List<StudentDocument> findByStudentIdAndCategory(Long studentId, Enums.DocumentCategory category);
    Optional<StudentDocument> findByIdAndStudentId(Long id, Long studentId);
    List<StudentDocument> findByVerificationStatusOrderByUploadedAtAsc(Enums.VerificationStatus status);
}
