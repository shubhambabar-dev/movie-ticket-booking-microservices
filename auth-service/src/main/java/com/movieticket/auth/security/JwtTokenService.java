package com.movieticket.auth.security;

import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class JwtTokenService {

    private final JwtKeyProvider keyProvider;
    private final long accessTokenTtlSeconds;

    public JwtTokenService(
            JwtKeyProvider keyProvider,
            @Value("${app.jwt.access-token-ttl-seconds:900}") long accessTokenTtlSeconds
    ) {
        this.keyProvider = keyProvider;
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    /**
     * Issues a signed RS256 JWT containing only user ID, roles, expiry, and kid header.
     */
    public String generateAccessToken(UUID userId, String rolesCsv) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(accessTokenTtlSeconds);
        List<String> roles = Arrays.stream(rolesCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        return Jwts.builder()
                .header().keyId(keyProvider.getActiveKeyId()).and()
                .subject(userId.toString())
                .claim("roles", roles)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(keyProvider.getPrivateKey(), Jwts.SIG.RS256)
                .compact();
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }
}
