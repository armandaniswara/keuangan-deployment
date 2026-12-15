package com.example.Keuangan.config;

import com.example.Keuangan.entity.User;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtTokenProvider {
    private final JwtProperties jwtProperties;
    private final byte[] key;
    private final JWSAlgorithm algorithm;

    public JwtTokenProvider(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
        key = jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8);
        // Preserve the previous signing algorithm for existing sessions.
        algorithm = key.length >= 64 ? JWSAlgorithm.HS512 :
                key.length >= 48 ? JWSAlgorithm.HS384 : JWSAlgorithm.HS256;
    }

    public String generateToken(User user) {
        return issue(user, "access", getAccessTokenExpirationMs());
    }

    public String generateRefreshToken(User user) {
        return issue(user, "refresh", getRefreshTokenExpirationMs());
    }

    private String issue(User user, String purpose, long ttl) {
        Date now = new Date();
        var claims = new JWTClaimsSet.Builder()
                .jwtID(UUID.randomUUID().toString())
                .subject(user.getUsername())
                .claim("id", user.getId())
                .claim("provider", "google")
                .claim("use", purpose)
                .issueTime(now)
                .expirationTime(new Date(now.getTime() + ttl))
                .build();
        var jwt = new SignedJWT(new JWSHeader(algorithm), claims);
        try {
            jwt.sign(new MACSigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Tidak dapat menandatangani sesi", e);
        }
    }

    private JWTClaimsSet verified(String token) {
        if (token == null || token.length() > 8192) throw new IllegalArgumentException("Invalid token");
        try {
            var jwt = SignedJWT.parse(token);
            if (!algorithm.equals(jwt.getHeader().getAlgorithm())
                    || jwt.getHeader().getCustomParam("zip") != null
                    || !jwt.verify(new MACVerifier(key))) {
                throw new IllegalArgumentException("Invalid signature or header");
            }
            var claims = jwt.getJWTClaimsSet();
            if (!"google".equals(claims.getClaim("provider")) || claims.getSubject() == null
                    || claims.getExpirationTime() == null || !(claims.getClaim("id") instanceof Number)) {
                throw new IllegalArgumentException("Invalid session");
            }
            return claims;
        } catch (ParseException | JOSEException e) {
            throw new IllegalArgumentException("Invalid token", e);
        }
    }

    public long getAccessTokenExpirationMs() { return jwtProperties.getExpirationMs(); }
    public long getRefreshTokenExpirationMs() { return jwtProperties.getRefreshExpirationMs(); }
    public String getUsernameFromToken(String token) { return verified(token).getSubject(); }
    public Long getUserIdFromToken(String token) { return ((Number) verified(token).getClaim("id")).longValue(); }
    public Date getExpirationDateFromToken(String token) { return verified(token).getExpirationTime(); }
    public boolean isTokenExpired(String token) { return !getExpirationDateFromToken(token).after(new Date()); }

    public boolean validateToken(String token, User user) {
        return validateToken(token) && getUsernameFromToken(token).equals(user.getUsername());
    }

    public boolean validateToken(String token) { return validFor(token, "access"); }
    public boolean validateRefreshToken(String token) { return validFor(token, "refresh"); }

    private boolean validFor(String token, String purpose) {
        try {
            var claims = verified(token);
            return purpose.equals(claims.getClaim("use")) && claims.getExpirationTime().after(new Date());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
