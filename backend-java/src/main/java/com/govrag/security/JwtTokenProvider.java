package com.govrag.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final long expirationSeconds;

    public JwtTokenProvider(
            @Value("${govrag.jwt.secret}") String secret,
            @Value("${govrag.jwt.expiration-seconds:86400}") long expirationSeconds
    ) {
        String padded = secret.length() >= 32 ? secret : (secret + "0".repeat(32 - secret.length()));
        this.key = Keys.hmacShaKeyFor(padded.getBytes(StandardCharsets.UTF_8));
        this.expirationSeconds = expirationSeconds;
    }

    public String generateToken(UserPrincipal principal) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(principal.getUsername())
                .claims(Map.of(
                        "uid", principal.getUserId(),
                        "displayName", principal.getDisplayName(),
                        "role", principal.getRole(),
                        "department", principal.getDepartment(),
                        "clearanceLevel", principal.getClearanceLevel()
                ))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expirationSeconds)))
                .signWith(key)
                .compact();
    }

    public UserPrincipal parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Number uid = claims.get("uid", Number.class);
        Number clearance = claims.get("clearanceLevel", Number.class);
        return new UserPrincipal(
                uid.longValue(),
                claims.getSubject(),
                claims.get("displayName", String.class),
                claims.get("role", String.class),
                claims.get("department", String.class),
                clearance.intValue()
        );
    }

    public long getExpirationSeconds() {
        return expirationSeconds;
    }
}
