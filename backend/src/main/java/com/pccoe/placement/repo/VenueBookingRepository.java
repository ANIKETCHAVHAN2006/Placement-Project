package com.pccoe.placement.repo;

import com.pccoe.placement.model.VenueBooking;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface VenueBookingRepository extends JpaRepository<VenueBooking, Long> {
    List<VenueBooking> findByOpportunityIdOrderByStartsAtAsc(Long opportunityId);
    /** Bookings of a room that overlap [from, to). */
    List<VenueBooking> findByVenueIdAndStartsAtBeforeAndEndsAtAfter(Long venueId, LocalDateTime to, LocalDateTime from);
    List<VenueBooking> findByStartsAtBeforeAndEndsAtAfterOrderByStartsAtAsc(LocalDateTime to, LocalDateTime from);
    long countByVenueId(Long venueId);
}
