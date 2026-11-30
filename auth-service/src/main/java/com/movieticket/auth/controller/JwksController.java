package com.movieticket.auth.controller;

import com.movieticket.auth.security.JwtKeyProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@Tag(name = "JWKS", description = "Public RS256 key discovery endpoint consumed by all services and the API Gateway")
public class JwksController {

    private final JwtKeyProvider keyProvider;

    public JwksController(JwtKeyProvider keyProvider) {
        this.keyProvider = keyProvider;
    }

    @Operation(summary = "Get JSON Web Key Set",
               description = "Returns the RSA public key(s) used to verify JWTs in RFC 7517 JWK Set format. " +
                              "The API Gateway and all downstream services cache this and refresh on unknown 'kid'.")
    @ApiResponse(responseCode = "200", description = "JWKS returned",
                 content = @Content(mediaType = "application/json"))
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return keyProvider.getJwkSet();
    }
}
