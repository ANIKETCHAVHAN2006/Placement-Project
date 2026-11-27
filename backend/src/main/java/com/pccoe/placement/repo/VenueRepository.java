package com.pccoe.placement.repo;

import com.pccoe.placement.model.Venue;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VenueRepository extends JpaRepository<Venue, Long> {
    List<Venue> findAllByOrderByBuildingAscNameAsc();
}
