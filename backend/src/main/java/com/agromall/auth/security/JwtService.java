package com.agromall.auth.security;

import com.agromall.user.domain.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;

@Service
public class JwtService {

    private final SecretKey key;
    private final Duration accessTokenTtl;
    private final Duration rememberTokenTtl;
    private final Clock clock;

    @Autowired
    public JwtService(
            @Value("${agromall.jwt.secret}") String secret,
            @Value("${agromall.jwt.access-token-minutes:30}") long accessTokenMinutes,
            @Value("${agromall.jwt.remember-token-days:30}") long rememberTokenDays
    ) {
        this(secret, Duration.ofMinutes(accessTokenMinutes), Duration.ofDays(rememberTokenDays), Clock.systemUTC());
    }

    JwtService(String secret, Duration accessTokenTtl, Duration rememberTokenTtl, Clock clock) {
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalArgumentException("JWT secret must be at least 256 bits");
        }
        this.key = Keys.hmacShaKeyFor(secretBytes);
        this.accessTokenTtl = accessTokenTtl;
        this.rememberTokenTtl = rememberTokenTtl;
        this.clock = clock;
    }

    public String issue(User user, Set<String> roles) {
        return issue(user, roles, false);
    }

    public String issue(User user, Set<String> roles, boolean rememberMe) {
        Instant now = clock.instant();
        Duration ttl = rememberMe ? rememberTokenTtl : accessTokenTtl;
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("username", user.getUsername())
                .claim("roles", roles)
                .claim("ver", user.getVersion() == null ? 0 : user.getVersion())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key)
                .compact();
    }

    public JwtPrincipal parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        Long userId = Long.valueOf(claims.getSubject());
        String username = claims.get("username", String.class);
        @SuppressWarnings("unchecked")
        List<String> roles = claims.get("roles", List.class);
        Integer tokenVersion = claims.get("ver", Integer.class);
        return new JwtPrincipal(userId, username, Set.copyOf(roles), tokenVersion == null ? 0 : tokenVersion);
    }

    public record JwtPrincipal(Long userId, String username, Set<String> roles, Integer tokenVersion) {
        public JwtPrincipal(Long userId, String username, Set<String> roles) {
            this(userId, username, roles, 0);
        }
    }
}
