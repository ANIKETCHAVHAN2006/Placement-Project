package com.pccoe.placement.repo;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Offer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OfferRepository extends JpaRepository<Offer, Long> {
    List<Offer> findByStudent_IdOrderByIssuedAtDesc(Long studentId);
    List<Offer> findAllByOrderByIssuedAtDesc();
    Optional<Offer> findFirstByApplicationId(Long applicationId);
    List<Offer> findByStatusAndRespondByBefore(Enums.OfferStatus status, LocalDateTime time);
    List<Offer> findByStatus(Enums.OfferStatus status);
}
