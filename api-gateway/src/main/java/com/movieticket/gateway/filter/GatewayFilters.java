package com.movieticket.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Objects;
import java.util.UUID;

@Configuration
public class GatewayFilters {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String USER_ID_HEADER = "X-User-Id";

    @Bean
    public GlobalFilter correlationAndHeaderSanitizerFilter() {
        return new CorrelationAndHeaderSanitizerFilter();
    }

    @Bean
    @Primary
    public KeyResolver userOrIpKeyResolver() {
        return exchange -> ReactiveSecurityContextHolder.getContext()
                .map(ctx -> ctx.getAuthentication())
                .filter(auth -> auth instanceof JwtAuthenticationToken)
                .map(auth -> ((JwtAuthenticationToken) auth).getToken().getSubject())
                .switchIfEmpty(Mono.fromSupplier(() -> extractClientIp(exchange)));
    }

    @Bean
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(extractClientIp(exchange));
    }

    private static String extractClientIp(ServerWebExchange exchange) {
        if (exchange.getRequest().getRemoteAddress() != null) {
            return exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
        }
        return "unknown";
    }

    static class CorrelationAndHeaderSanitizerFilter implements GlobalFilter, Ordered {

        @Override
        public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
            String correlationId = exchange.getRequest().getHeaders().getFirst(CORRELATION_ID_HEADER);
            if (correlationId == null || correlationId.isBlank()) {
                correlationId = UUID.randomUUID().toString();
            }
            final String finalCorrelationId = correlationId;

            return ReactiveSecurityContextHolder.getContext()
                    .map(ctx -> ctx.getAuthentication())
                    .filter(auth -> auth instanceof JwtAuthenticationToken)
                    .map(auth -> ((Jwt) auth.getPrincipal()).getSubject())
                    .defaultIfEmpty("")
                    .flatMap(userId -> {
                        ServerHttpRequest.Builder mutated = exchange.getRequest().mutate()
                                .headers(headers -> {
                                    headers.remove(USER_ID_HEADER);
                                    headers.set(CORRELATION_ID_HEADER, finalCorrelationId);
                                    if (!userId.isBlank()) {
                                        headers.set(USER_ID_HEADER, userId);
                                    }
                                });
                        exchange.getResponse().getHeaders().set(CORRELATION_ID_HEADER, finalCorrelationId);
                        return chain.filter(exchange.mutate().request(mutated.build()).build());
                    });
        }

        @Override
        public int getOrder() {
            return -10;
        }
    }
}
