package com.pccoe.placement.repo;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.ImportedNotice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ImportedNoticeRepository extends JpaRepository<ImportedNotice, Long> {
    List<ImportedNotice> findBySourceOrderByReceivedAtDesc(Enums.ImportSource source);
    List<ImportedNotice> findAllByOrderByReceivedAtDesc();
    java.util.Optional<ImportedNotice> findFirstByContentHash(String contentHash);
}
