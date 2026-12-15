package com.example.Keuangan.config;

import com.example.Keuangan.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import java.util.function.Function;
import javax.crypto.SecretKey;

@Component
public class JwtTokenProvider {

    private final JwtProperties jwtProperties;

    public JwtTokenProvider(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
    }

    private SecretKey getSignInKey() {
        return Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(User user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProperties.getExpirationMs());

        return Jwts.builder()
                .id(java.util.UUID.randomUUID().toString())
                .claim("use", "access")
                .subject(user.getUsername())
                .claim("provider", "google")
                .claim("id", user.getId())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(getSignInKey())
                .compact();
    }

    public String generateRefreshToken(User user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProperties.getRefreshExpirationMs());

        return Jwts.builder()
                .id(java.util.UUID.randomUUID().toString())
                .claim("use", "refresh")
                .subject(user.getUsername())
                .claim("provider", "google")
                .claim("id", user.getId())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(getSignInKey())
                .compact();
    }

    public long getAccessTokenExpirationMs() {
        return jwtProperties.getExpirationMs();
    }

    public long getRefreshTokenExpirationMs() {
        return jwtProperties.getRefreshExpirationMs();
    }

    public String getUsernameFromToken(String token) {
        return getClaimFromToken(token, Claims::getSubject);
    }

    public Long getUserIdFromToken(String token) {
        Claims claims = getAllClaims(token);
        return claims.get("id", Long.class);
    }

    public Date getExpirationDateFromToken(String token) {
        return getClaimFromToken(token, Claims::getExpiration);
    }

    public <T> T getClaimFromToken(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = getAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims getAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isTokenExpired(String token) {
        final Date expiration = getExpirationDateFromToken(token);
        return !expiration.after(new Date());
    }

    public boolean validateToken(String token, User user) {
        final String username = getUsernameFromToken(token);
        return username.equals(user.getUsername()) && validateToken(token);
    }

    public boolean validateToken(String token) {
        return validFor(token, "access");
    }

    public boolean validateRefreshToken(String token) {
        return validFor(token, "refresh");
    }

    private boolean validFor(String token, String use) {
        try {
            Claims claims = getAllClaims(token);
            return "google".equals(claims.get("provider")) && use.equals(claims.get("use"))
                    && claims.getExpiration().after(new Date());
        } catch (Exception e) {
            return false;
        }
    }
}
