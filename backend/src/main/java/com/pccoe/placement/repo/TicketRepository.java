package com.pccoe.placement.repo;

import com.pccoe.placement.model.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findByStudentIdOrderByUpdatedAtDesc(Long studentId);
    List<Ticket> findAllByOrderByUpdatedAtDesc();
    long countByStudentIdAndStatusNot(Long studentId, String status);
}
