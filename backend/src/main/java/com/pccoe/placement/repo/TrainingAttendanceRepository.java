package com.pccoe.placement.repo;

import com.pccoe.placement.model.TrainingAttendance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TrainingAttendanceRepository extends JpaRepository<TrainingAttendance, Long> {
    List<TrainingAttendance> findBySessionId(Long sessionId);
    List<TrainingAttendance> findByStudentId(Long studentId);
    Optional<TrainingAttendance> findBySessionIdAndStudentId(Long sessionId, Long studentId);
    long countBySessionId(Long sessionId);

    @Query("select a.sessionId, count(a) from TrainingAttendance a group by a.sessionId")
    List<Object[]> countsBySession();
}
