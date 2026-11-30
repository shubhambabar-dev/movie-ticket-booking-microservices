package com.movieticket.seatlock.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI seatLockServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Seat Lock Service API")
                        .description("Manages temporary seat locks in Redis (5-minute TTL) using an atomic Lua " +
                                "all-or-nothing strategy. A ZSET-based scheduled job detects expiries and publishes " +
                                "seat-lock-expired events to Kafka. Consumes seat-lock-requested events via Kafka " +
                                "and responds with seat-lock-confirmed or seat-lock-failed.")
                        .version("1.0.0")
                        .contact(new Contact().name("Movie Ticket Booking Team").email("dev@movieticket.com"))
                        .license(new License().name("MIT")))
                .servers(List.of(
                        new Server().url("http://localhost:8083").description("Direct — Seat Lock Service"),
                        new Server().url("http://localhost:8080").description("Via API Gateway")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
