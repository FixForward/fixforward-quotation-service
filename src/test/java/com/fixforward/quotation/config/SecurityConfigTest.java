package com.fixforward.quotation.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class SecurityConfigTest {
    private final SecurityConfig configuration = new SecurityConfig();

    @Test
    void customerRolesAreAcceptedFromHs256AndMachineScopesAreIgnored() {
        Jwt jwt = Jwt.withTokenValue("customer")
                .header("alg", "HS256")
                .claim("roles", List.of("ROLE_CUSTOMER", "ROLE_PROVIDER"))
                .claim("scope", "matching.read")
                .build();

        assertThat(authorities(jwt)).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_CUSTOMER", "ROLE_PROVIDER");
    }

    @Test
    void machineScopesAreAcceptedOnlyFromRs256MachineTokens() {
        Jwt jwt = Jwt.withTokenValue("machine")
                .header("alg", "RS256")
                .claim("client_id", "quotation-service")
                .claim("scope", "matching.read")
                .claim("roles", List.of("ROLE_PROVIDER"))
                .build();

        assertThat(authorities(jwt)).extracting(GrantedAuthority::getAuthority)
                .containsExactly("SCOPE_matching.read");
    }

    private List<GrantedAuthority> authorities(Jwt jwt) {
        return configuration.extractAuthorities(jwt).stream().toList();
    }
}
