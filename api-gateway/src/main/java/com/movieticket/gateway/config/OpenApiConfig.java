package com.movieticket.gateway.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI gatewayOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Movie Ticket Booking — API Gateway")
                        .description("Single external entry point. Validates RS256 JWTs, enforces rate limits " +
                                "(Redis-backed), propagates X-Correlation-Id, strips client-supplied X-User-Id, " +
                                "and routes to auth, catalog, seat-lock, booking, and payment services.")
                        .version("1.0.0")
                        .contact(new Contact().name("Movie Ticket Booking Team").email("dev@movieticket.com"))
                        .license(new License().name("MIT")))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("API Gateway")));
    }
}
