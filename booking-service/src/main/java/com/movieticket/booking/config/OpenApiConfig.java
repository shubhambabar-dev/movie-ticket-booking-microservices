package com.movieticket.booking.config;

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
    public OpenAPI bookingServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Booking Service API")
                        .description("Core booking lifecycle — create, poll, cancel, and list bookings. " +
                                "Uses an async seat-lock flow: POST /bookings returns 202 Accepted; poll " +
                                "GET /bookings/{id} until status reaches LOCKED then pay via payment-service. " +
                                "State machine: PENDING_LOCK → LOCKED → CONFIRMED | EXPIRED | CANCELLED. " +
                                "Implements transactional outbox, idempotency keys, and Kafka DLQ.")
                        .version("1.0.0")
                        .contact(new Contact().name("Movie Ticket Booking Team").email("dev@movieticket.com"))
                        .license(new License().name("MIT")))
                .servers(List.of(
                        new Server().url("http://localhost:8084").description("Direct — Booking Service"),
                        new Server().url("http://localhost:8080").description("Via API Gateway")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Pass the accessToken from POST /auth/login.")));
    }
}
