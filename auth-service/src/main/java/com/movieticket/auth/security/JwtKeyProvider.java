package com.movieticket.auth.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.security.*;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;

/**
 * Manages RS256 signing keys and exposes public keys in JWKS format.
 */
@Component
public class JwtKeyProvider {

    private final String activeKeyId;
    private final RSAPrivateKey privateKey;
    private final RSAPublicKey publicKey;
    private final Map<String, RSAPublicKey> publicKeys = new LinkedHashMap<>();

    public JwtKeyProvider(
            @Value("${app.jwt.key-id:key-1}") String activeKeyId,
            @Value("${app.jwt.private-key-base64:}") String privateKeyBase64,
            @Value("${app.jwt.public-key-base64:}") String publicKeyBase64
    ) {
        this.activeKeyId = activeKeyId;
        if (privateKeyBase64 != null && !privateKeyBase64.isBlank()
                && publicKeyBase64 != null && !publicKeyBase64.isBlank()) {
            this.privateKey = parsePrivateKey(privateKeyBase64);
            this.publicKey = parsePublicKey(publicKeyBase64);
        } else {
            KeyPair pair = generateRsaKeyPair();
            this.privateKey = (RSAPrivateKey) pair.getPrivate();
            this.publicKey = (RSAPublicKey) pair.getPublic();
        }
        this.publicKeys.put(this.activeKeyId, this.publicKey);
    }

    public String getActiveKeyId() {
        return activeKeyId;
    }

    public RSAPrivateKey getPrivateKey() {
        return privateKey;
    }

    public RSAPublicKey getPublicKey() {
        return publicKey;
    }

    public Map<String, Object> getJwkSet() {
        List<Map<String, Object>> keys = new ArrayList<>();
        for (Map.Entry<String, RSAPublicKey> entry : publicKeys.entrySet()) {
            RSAPublicKey key = entry.getValue();
            Map<String, Object> jwk = new LinkedHashMap<>();
            jwk.put("kty", "RSA");
            jwk.put("use", "sig");
            jwk.put("alg", "RS256");
            jwk.put("kid", entry.getKey());
            jwk.put("n", base64UrlUnsigned(key.getModulus()));
            jwk.put("e", base64UrlUnsigned(key.getPublicExponent()));
            keys.add(jwk);
        }
        return Map.of("keys", keys);
    }

    private static String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA algorithm unavailable", e);
        }
    }

    private static RSAPrivateKey parsePrivateKey(String base64) {
        try {
            byte[] decoded = Base64.getDecoder().decode(base64.trim());
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return (RSAPrivateKey) kf.generatePrivate(new PKCS8EncodedKeySpec(decoded));
        } catch (Exception e) {
            throw new IllegalStateException("Invalid RS256 private key", e);
        }
    }

    private static RSAPublicKey parsePublicKey(String base64) {
        try {
            byte[] decoded = Base64.getDecoder().decode(base64.trim());
            KeyFactory kf = KeyFactory.getInstance("RSA");
            return (RSAPublicKey) kf.generatePublic(new X509EncodedKeySpec(decoded));
        } catch (Exception e) {
            throw new IllegalStateException("Invalid RS256 public key", e);
        }
    }
}
