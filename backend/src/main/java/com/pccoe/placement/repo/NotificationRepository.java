package com.pccoe.placement.repo;

import com.pccoe.placement.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop100ByStudentIdOrderByCreatedAtDesc(Long studentId);
    long countByStudentIdAndReadFlagFalse(Long studentId);
    Optional<Notification> findByIdAndStudentId(Long id, Long studentId);
    List<Notification> findByStudentIdAndReadFlagFalse(Long studentId);

    /** Students with summary items waiting from before the given time. */
    @org.springframework.data.jpa.repository.Query("select distinct n.student.id from Notification n where n.emailState = 'DIGEST' and n.createdAt <= :due")
    List<Long> studentsWithDigestDue(LocalDateTime due);

    @org.springframework.data.jpa.repository.Query("select n from Notification n join fetch n.student where n.student.id = :studentId and n.emailState = 'DIGEST' and n.createdAt <= :due order by n.createdAt")
    List<Notification> digestItems(Long studentId, LocalDateTime due);

    long countByEmailState(String emailState);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Query("update Notification n set n.emailState = :state where n.id in :ids")
    int setEmailState(java.util.Collection<Long> ids, String state);
}
