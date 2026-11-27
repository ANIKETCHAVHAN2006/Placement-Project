package com.pccoe.placement.security;

import com.pccoe.placement.model.Student;
import com.pccoe.placement.model.User;
import com.pccoe.placement.repo.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Resolves the logged-in user / student for the current request. */
@Component
public class CurrentUser {
    private final UserRepository users;

    public CurrentUser(UserRepository users) {
        this.users = users;
    }

    public AuthUser principal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthUser u)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return u;
    }

    public User user() {
        return users.findById(principal().userId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    public Student student() {
        Student s = user().getStudent();
        if (s == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a student account");
        return s;
    }

    public String username() {
        try {
            return principal().username();
        } catch (ResponseStatusException e) {
            return "system";
        }
    }
}
