package com.pccoe.placement.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    static final String PAGE_CSP = "default-src 'self'; script-src 'self' https://accounts.google.com/gsi/client; "
            + "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com https://accounts.google.com/gsi/style; font-src 'self' https://fonts.gstatic.com; "
            + "img-src 'self' data: blob:; connect-src 'self' https://accounts.google.com/gsi/; frame-src 'self' blob: https://accounts.google.com/gsi/; "
            + "worker-src 'self'; manifest-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'; upgrade-insecure-requests";


    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter) throws Exception {
        http
            // CSRF: session cookie is SameSite=Strict and JwtAuthFilter requires X-Requested-With on unsafe requests.
            .csrf(csrf -> csrf.disable())
            .cors(cors -> {})
            .headers(h -> h
                .frameOptions(f -> f.sameOrigin())
                .contentTypeOptions(c -> {})
                .referrerPolicy(r -> r.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
                .addHeaderWriter((req, res) -> {
                    if (req.getRequestURI().startsWith("/api/")) {
                        res.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()");
                        // API responses are data only: nothing may be executed or framed.
                        res.setHeader("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
                        if (!req.getRequestURI().startsWith("/api/public/logos/")) res.setHeader("Cache-Control", "no-store");
                    } else {
                        // The web pages, when the backend serves them itself (single-container demo on Render). Same
                        // policy nginx sets in the full deployment (deploy/nginx/snippets/security-headers.conf).
                        res.setHeader("Permissions-Policy", "camera=(self), microphone=(), geolocation=(), payment=(), usb=()");
                        res.setHeader("Cross-Origin-Opener-Policy", "same-origin-allow-popups");
                        res.setHeader("Content-Security-Policy", PAGE_CSP);
                    }
                }))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/auth/**", "/api/public/**", "/h2-console/**", "/error").permitAll()
                .requestMatchers("/api/integrations/whatsapp/webhook").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/api/student/**").hasRole("STUDENT")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/coordinator/**").hasAnyRole("COORDINATOR", "ADMIN")
                .requestMatchers("/api/recruiter/**").hasRole("RECRUITER")
                .requestMatchers("/api/driveday/**").hasAnyRole("ADMIN", "COORDINATOR")
                .requestMatchers("/api/staff/**").hasAnyRole("ADMIN", "COORDINATOR")
                .requestMatchers("/api/analytics/**").hasAnyRole("COORDINATOR", "ADMIN")
                .requestMatchers("/api/**").authenticated()
                // everything outside /api is the web app's files (served only when app.frontend-dir is set)
                .anyRequest().permitAll())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins}") String origins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::trim).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Content-Disposition"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
