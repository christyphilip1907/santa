package com.company.santa.service;

import com.company.santa.config.SantaProperties;
import com.company.santa.domain.Employee;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {

    private static final String CLAIM_USER_ID = "uid";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_NAME = "name";

    private final SecretKey key;
    private final Duration validity;

    public JwtService(SantaProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.jwt().secret().getBytes(StandardCharsets.UTF_8));
        this.validity = Duration.ofHours(properties.jwt().expirationHours());
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }

    public IssuedToken issue(Employee employee) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(validity);
        String token = Jwts.builder()
                .subject(employee.getEmpCode())
                .claim(CLAIM_USER_ID, employee.getId())
                .claim(CLAIM_ROLE, employee.getRole().name())
                .claim(CLAIM_NAME, employee.getName())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * Verifies signature and expiry. Throws {@link io.jsonwebtoken.JwtException} when invalid.
     */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public Long userId(Claims claims) {
        Object value = claims.get(CLAIM_USER_ID);
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException("Token has no user id");
        }
        return number.longValue();
    }
}
