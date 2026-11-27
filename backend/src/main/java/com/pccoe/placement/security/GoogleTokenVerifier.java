package com.pccoe.placement.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Verifies a Google Sign-In ID token (from the "Sign in with Google" button): signature against Google's public
 * keys, issuer, audience (our OAuth client ID), expiry, verified email, and that the account belongs to the
 * college Google Workspace (hd claim = pccoepune.org). Personal gmail.com accounts are rejected.
 */
@Component
public class GoogleTokenVerifier {
    public static final String GOOGLE_JWKS = "https://www.googleapis.com/oauth2/v3/certs";

    public record GoogleIdentity(String subject, String email, String name, String domain) {}

    private final String clientId;
    private final List<String> domains;
    private volatile JwtDecoder decoder;

    @org.springframework.beans.factory.annotation.Autowired
    public GoogleTokenVerifier(@Value("${app.google.client-id:}") String clientId,
                               @Value("${app.auth.allowed-email-domains}") String domains) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.domains = Arrays.stream(domains.split(",")).map(d -> d.trim().toLowerCase(Locale.ROOT).replaceFirst("^@", ""))
                .filter(d -> !d.isEmpty()).toList();
    }

    /** For tests: verify tokens signed by a local key instead of Google's. */
    public GoogleTokenVerifier(String clientId, List<String> domains, NimbusJwtDecoder testDecoder) {
        this.clientId = clientId;
        this.domains = domains;
        testDecoder.setJwtValidator(validator());
        this.decoder = testDecoder;
    }

    public boolean enabled() {
        return !clientId.isEmpty();
    }

    public String clientId() {
        return clientId;
    }

    private OAuth2TokenValidator<Jwt> validator() {
        OAuth2TokenValidator<Jwt> issuer = jwt -> {
            String iss = jwt.getClaimAsString("iss");
            return "accounts.google.com".equals(iss) || "https://accounts.google.com".equals(iss)
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong issuer", null));
        };
        OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience() != null && jwt.getAudience().contains(clientId)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Token is for another app", null));
        return new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(), issuer, audience);
    }

    private JwtDecoder decoder() {
        if (decoder == null) {
            synchronized (this) {
                if (decoder == null) {
                    NimbusJwtDecoder d = NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWKS).build();
                    d.setJwtValidator(validator());
                    decoder = d;
                }
            }
        }
        return decoder;
    }

    public GoogleIdentity verify(String idToken) {
        if (!enabled()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Google sign-in is not set up on this server");
        Jwt jwt;
        try {
            jwt = decoder().decode(idToken);
        } catch (JwtException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google sign-in could not be verified. Try again.");
        }
        String email = Optional.ofNullable(jwt.getClaimAsString("email")).orElse("").toLowerCase(Locale.ROOT);
        Object verified = jwt.getClaims().get("email_verified");
        if (!(Boolean.TRUE.equals(verified) || "true".equals(String.valueOf(verified))))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your Google email is not verified");
        String hd = Optional.ofNullable(jwt.getClaimAsString("hd")).orElse("").toLowerCase(Locale.ROOT);
        String emailDomain = email.contains("@") ? email.substring(email.indexOf('@') + 1) : "";
        if (!domains.isEmpty() && (!domains.contains(hd) || !domains.contains(emailDomain)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use your college Google account (@" + String.join(", @", domains) + ")");
        return new GoogleIdentity(jwt.getSubject(), email, jwt.getClaimAsString("name"), hd);
    }
}
