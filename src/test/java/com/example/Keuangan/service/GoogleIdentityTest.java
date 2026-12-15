package com.example.Keuangan.service;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import java.time.Instant;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class GoogleIdentityTest {
    private final GoogleIdentity google = new GoogleIdentity("client","first@gmail.com","second@gmail.com");

    private Jwt.Builder claims(String email) {
        return Jwt.withTokenValue("test").header("alg","RS256").subject("123")
                .issuer("https://accounts.google.com").audience(List.of("client"))
                .claim("email",email).claim("email_verified",true).expiresAt(Instant.now().plusSeconds(60));
    }

    @Test void onlyTwoVerifiedAddresses() {
        for(String email:List.of("first@gmail.com","second@gmail.com"))
            assertThat(google.verifiedEmail(claims(email).build())).contains(email);
        assertThat(google.verifiedEmail(claims("third@gmail.com").build())).isEmpty();
        assertThat(google.verifiedEmail(claims("first@gmail.com").claim("email_verified",false).build())).isEmpty();
    }

    @Test void rejectInvalidCredentials() {
        assertThat(google.verify("not-a-token")).isEmpty();
        assertThat(google.verifiedEmail(claims("first@gmail.com").audience(List.of("wrong")).build())).isEmpty();
        assertThat(google.verifiedEmail(claims("first@gmail.com").issuer("https://example.org").build())).isEmpty();
        assertThat(google.verifiedEmail(claims("first@gmail.com").expiresAt(Instant.now().minusSeconds(1)).build())).isEmpty();
    }
}
