package com.tomatolive.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomatolive.common.ApiError;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;

@Configuration
@EnableWebFluxSecurity
class GatewaySecurity {
    @Bean
    ReactiveJwtDecoder jwtDecoder(@Value("${jwt.public-key}") RSAPublicKey key) {
        var decoder = NimbusReactiveJwtDecoder.withPublicKey(key).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("tomato-live"));
        return decoder;
    }

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http, ObjectMapper json) {
        ServerAuthenticationEntryPoint unauthorized = (exchange, failure) -> {
            var response = exchange.getResponse();
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            var error = new ApiError(Instant.now(), 401, "UNAUTHORIZED", "Authentication required",
                    exchange.getRequest().getPath().value(), UUID.randomUUID().toString(), List.of());
            try {
                return response.writeWith(reactor.core.publisher.Mono.just(
                        response.bufferFactory().wrap(json.writeValueAsBytes(error))));
            } catch (JsonProcessingException e) {
                return reactor.core.publisher.Mono.error(e);
            }
        };
        return http
                .csrf(c -> c.disable())
                .authorizeExchange(a -> a
                        .pathMatchers("/api/auth/register", "/api/auth/login", "/api/auth/refresh",
                                "/api/auth/logout", "/api/payments/webhook", "/api/eval/**",
                                "/actuator/health/**", "/docs", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(unauthorized)
                        .jwt(org.springframework.security.config.Customizer.withDefaults()))
                .build();
    }
}
