package com.agentgate.agentgate.security;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security on every endpoint (C3, FR2). Agents authenticate with
 * OAuth2 client credentials (scope agentgate.tools.read); approvers need
 * agentgate.approvals; administrators need agentgate.registry.admin.
 * Controllers repeat the rule with {@code @PreAuthorize} (method security)
 * so a mapping mistake here cannot open an endpoint.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    static final String AGENT = "SCOPE_agentgate.tools.read";
    static final String APPROVER = "SCOPE_agentgate.approvals";
    static final String ADMIN = "SCOPE_agentgate.registry.admin";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html",
                                "/swagger-ui/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/playground.html",
                                "/approvals.html", "/console.html", "/assets/**").permitAll()
                        .requestMatchers("/mcp", "/mcp/**", "/api/gateway/**").hasAuthority(AGENT)
                        .requestMatchers("/api/approvals", "/api/approvals/**").hasAnyAuthority(APPROVER, ADMIN)
                        .requestMatchers("/api/**", "/actuator/**").hasAuthority(ADMIN)
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.decoder(decoder)));
        return http.build();
    }

    /**
     * Lazy decoder: the issuer's keys are fetched on first use, so the
     * gateway starts even while the authorization server is still booting.
     * Tokens must come from the configured issuer and name "agentgate" as audience.
     */
    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${agentgate.security.jwt.issuer-uri}") String issuer,
            @Value("${agentgate.security.jwt.jwk-set-uri:}") String jwkSetUri,
            @Value("${agentgate.security.jwt.audience:agentgate}") String audience) {
        return new SupplierJwtDecoder(() -> {
            NimbusJwtDecoder decoder = jwkSetUri == null || jwkSetUri.isBlank()
                    ? NimbusJwtDecoder.withIssuerLocation(issuer).build()
                    : NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
            OAuth2TokenValidator<Jwt> audienceValidator = jwt ->
                    jwt.getAudience() != null && jwt.getAudience().contains(audience)
                            ? OAuth2TokenValidatorResult.success()
                            : OAuth2TokenValidatorResult.failure(
                                    new OAuth2Error("invalid_token", "Invalid audience", null));
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                    JwtValidators.createDefaultWithIssuer(issuer), audienceValidator));
            return decoder;
        });
    }
}
