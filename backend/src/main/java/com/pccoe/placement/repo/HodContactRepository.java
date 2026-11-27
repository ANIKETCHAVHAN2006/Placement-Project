package com.pccoe.placement.repo;

import com.pccoe.placement.model.HodContact;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HodContactRepository extends JpaRepository<HodContact, Long> {
    List<HodContact> findAllByOrderByDepartmentAscNameAsc();
    List<HodContact> findByActiveTrue();
}
