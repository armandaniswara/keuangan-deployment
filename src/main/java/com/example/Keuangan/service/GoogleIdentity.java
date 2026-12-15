package com.example.Keuangan.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class GoogleIdentity {
    private final String clientId;
    private final Set<String> emails;
    private final JwtDecoder decoder;

    public GoogleIdentity(@Value("${google.client-id:}") String clientId,
                          @Value("${kita.owner-email:}") String owner,
                          @Value("${kita.partner-email:}") String partner) {
        this.clientId = clientId.trim();
        this.emails = new HashSet<>(List.of(owner, partner));
        decoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
    }

    public String clientId() { return clientId; }

    public record Identity(String email, String subject) {}

    public Optional<Identity> verify(String token) {
        if (clientId.isBlank()) return Optional.empty();
        try {
            Jwt jwt = decoder.decode(token);
            return verifiedEmail(jwt).map(email -> new Identity(email, jwt.getSubject()));
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    Optional<String> verifiedEmail(Jwt jwt) {
        String issuer = jwt.getClaimAsString("iss");
        String email = jwt.getClaimAsString("email");
        if (!("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer))
                || jwt.getAudience()==null || !jwt.getAudience().contains(clientId)
                || (jwt.hasClaim("azp") && !clientId.equals(jwt.getClaimAsString("azp")))
                || jwt.getExpiresAt()==null || !jwt.getExpiresAt().isAfter(java.time.Instant.now())
                || jwt.getSubject()==null || jwt.getSubject().isBlank()
                || !Boolean.TRUE.equals(jwt.getClaims().get("email_verified"))
                || email==null || !email.endsWith("@gmail.com") || !emails.contains(email.toLowerCase(Locale.ROOT)))
            return Optional.empty();
        return Optional.of(email.toLowerCase(Locale.ROOT));
    }
}
