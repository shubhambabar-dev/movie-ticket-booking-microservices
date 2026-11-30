package com.movieticket.notification.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI notificationServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Notification Service API")
                        .description(
                                "Internal event-driven service that consumes Kafka events (booking confirmations, " +
                                "payment results) and delivers email/SMS/push notifications. " +
                                "No REST endpoints — exposes health and metrics via Spring Boot Actuator.")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Movie Ticket Engineering")
                                .email("engineering@movieticket.com"))
                        .license(new License()
                                .name("Apache 2.0")
                                .url("https://www.apache.org/licenses/LICENSE-2.0")))
                .addServersItem(new Server()
                        .url("http://localhost:8086")
                        .description("Local — Notification Service direct"));
    }
}
