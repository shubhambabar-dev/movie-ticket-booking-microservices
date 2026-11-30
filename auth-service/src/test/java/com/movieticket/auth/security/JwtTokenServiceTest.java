package com.movieticket.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceTest {

    @Test
    void generatesValidRs256JwtWithoutSensitiveClaims() {
        JwtKeyProvider keyProvider = new JwtKeyProvider("test-kid", "", "");
        JwtTokenService tokenService = new JwtTokenService(keyProvider, 900);

        UUID userId = UUID.randomUUID();
        String token = tokenService.generateAccessToken(userId, "ROLE_USER");

        Jws<Claims> parsed = Jwts.parser()
                .verifyWith(keyProvider.getPublicKey())
                .build()
                .parseSignedClaims(token);

        assertEquals("test-kid", parsed.getHeader().getKeyId());
        assertEquals(userId.toString(), parsed.getPayload().getSubject());
        assertNull(parsed.getPayload().get("email"));
        assertNull(parsed.getPayload().get("phone"));
        assertEquals(List.of("ROLE_USER"), parsed.getPayload().get("roles"));

        Map<String, Object> jwks = keyProvider.getJwkSet();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> keys = (List<Map<String, Object>>) jwks.get("keys");
        assertEquals(1, keys.size());
        assertEquals("test-kid", keys.get(0).get("kid"));
        assertEquals("RS256", keys.get(0).get("alg"));
    }
}
