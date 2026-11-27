package com.pccoe.placement.service;

import com.pccoe.placement.model.AuditLog;
import com.pccoe.placement.repo.AuditLogRepository;
import com.pccoe.placement.security.CurrentUser;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AuditService {
    private final AuditLogRepository repo;
    private final CurrentUser currentUser;

    public AuditService(AuditLogRepository repo, CurrentUser currentUser) {
        this.repo = repo;
        this.currentUser = currentUser;
    }

    public void log(String action, String details) {
        repo.save(new AuditLog(currentUser.username(), action, details));
    }

    /** For actions taken before a login token exists (e.g. student login steps). */
    public void logAs(String actor, String action, String details) {
        repo.save(new AuditLog(actor, action, details));
    }

    public List<AuditLog> recent() {
        return repo.findTop200ByOrderByAtDesc();
    }
}
