package com.pccoe.placement.security;

import com.pccoe.placement.model.Enums;
import com.pccoe.placement.model.Student;
import com.pccoe.placement.model.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

/**
 * Multi-college access: a staff account with a college set (e.g. a PCCOE&R placement officer) only sees and changes
 * that college's students and their data. Accounts without a college are group-level (all PCET colleges).
 */
@Component
public class CollegeScope {
    private final CurrentUser current;

    public CollegeScope(CurrentUser current) { this.current = current; }

    /** The college the current staff user is limited to, or null for group-level access. */
    public String college() {
        try {
            User u = current.user();
            if (u.getRole() == Enums.Role.STUDENT || u.getRole() == Enums.Role.RECRUITER) return null;
            return u.getCollege() == null || u.getCollege().isBlank() ? null : u.getCollege();
        } catch (ResponseStatusException e) {
            return null;
        }
    }

    public boolean allows(String studentCollege) {
        String c = college();
        return c == null || c.equalsIgnoreCase(Objects.toString(studentCollege, ""));
    }

    public boolean allows(Student s) { return s == null || allows(s.getCollege()); }

    /** 404 (not 403) so other colleges' records can't be probed. */
    public void check(Student s) {
        if (!allows(s)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    /** Settings that affect every college (policy, mailbox, staff accounts) need a group-level admin. */
    public void requireGroup() {
        if (college() != null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a group-level (all colleges) admin can change this");
    }
}
