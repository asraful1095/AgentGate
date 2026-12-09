package com.agentgate.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

import java.util.List;

/**
 * Minimal OAuth2 authorization server for the course setup (FR2): agents,
 * approvers and administrators are registered clients that obtain tokens
 * with the client-credentials grant. A full identity provider is out of scope.
 */
@SpringBootApplication
public class AuthServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServerApplication.class, args);
    }

    /** Every access token names AgentGate as its audience; the gateway checks it. */
    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> audienceCustomizer() {
        return context -> {
            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                context.getClaims().audience(List.of("agentgate"));
            }
        };
    }
}
