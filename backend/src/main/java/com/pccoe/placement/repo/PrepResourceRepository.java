package com.pccoe.placement.repo;

import com.pccoe.placement.model.PrepResource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PrepResourceRepository extends JpaRepository<PrepResource, Long> {
    List<PrepResource> findAllByOrderByCreatedAtDesc();
}
