package com.fixforward.quotation.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(this::extractAuthorities);
        return converter;
    }

    Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        boolean internalServiceToken = "RS256".equals(jwt.getHeaders().get("alg"))
                && (jwt.getClaims().containsKey("client_id")
                    || jwt.getClaims().containsKey("scope")
                    || jwt.getClaims().containsKey("scp"));
        if (!internalServiceToken) {
            Object roles = jwt.getClaims().get("roles");
            if (roles instanceof Collection<?> roleValues) {
                roleValues.stream().filter(String.class::isInstance)
                        .map(String.class::cast).map(SimpleGrantedAuthority::new)
                        .forEach(authorities::add);
            } else if (roles instanceof String role) {
                authorities.add(new SimpleGrantedAuthority(role));
            }
        } else {
            Object scopes = jwt.getClaims().get("scope");
            if (scopes == null) scopes = jwt.getClaims().get("scp");
            if (scopes instanceof String scopeString) {
                for (String scope : scopeString.split("\\s+")) {
                    if (!scope.isBlank()) authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope));
                }
            } else if (scopes instanceof Collection<?> scopeValues) {
                scopeValues.stream().filter(String.class::isInstance)
                        .map(String.class::cast)
                        .map(scope -> new SimpleGrantedAuthority("SCOPE_" + scope))
                        .forEach(authorities::add);
            }
        }
        return authorities;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            JwtAuthenticationConverter converter, JwtDecoder quotationJwtDecoder) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/quotations").hasAuthority("ROLE_PROVIDER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/quotations").hasAuthority("ROLE_CUSTOMER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/quotations/*").hasAnyAuthority("ROLE_CUSTOMER", "ROLE_PROVIDER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/quotations/*/analysis").hasAuthority("ROLE_CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/quotations/*/accept").hasAuthority("ROLE_CUSTOMER")
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/quotations/*/status").hasAuthority("ROLE_PROVIDER")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.decoder(quotationJwtDecoder).jwtAuthenticationConverter(converter)))
                .build();
    }
}
