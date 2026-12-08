package com.fixforward.quotation.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

class JwtConfigTest {
    private static final String SECRET =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String ISSUER = "http://identity.test";
    private static final String AUDIENCE = "fixforward-internal-services";

    private JwtConfig config;
    private javax.crypto.SecretKey secretKey;
    private RSAKey rsaKey;
    private HttpServer jwksServer;
    private String jwksUri;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() throws Exception {
        config = new JwtConfig();
        secretKey = config.quotationJwtSecretKey(SECRET);
        rsaKey = new RSAKeyGenerator(2048).keyID("quotation-test-key").generate();
        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwksServer.createContext("/oauth2/jwks", exchange -> {
            byte[] body = new JWKSet(rsaKey.toPublicJWK()).toString()
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        jwksServer.start();
        jwksUri = "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/oauth2/jwks";
        decoder = config.quotationJwtDecoder(secretKey, jwksUri, ISSUER, AUDIENCE);
    }

    @AfterEach
    void tearDown() {
        if (jwksServer != null) jwksServer.stop(0);
    }

    @Test
    void validatesIdentityHs256CustomerAndProviderTokens() {
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("provider@example.test")
                .issuedAt(now.minusSeconds(5))
                .expiresAt(now.plusSeconds(300))
                .claim("userId", "11111111-1111-4111-8111-111111111111")
                .claim("roles", List.of("ROLE_PROVIDER"))
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(
                org.springframework.security.oauth2.jwt.JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();

        Jwt decoded = decoder.decode(token);
        assertThat(decoded.getSubject()).isEqualTo("provider@example.test");
        assertThat(decoded.getClaimAsStringList("roles")).containsExactly("ROLE_PROVIDER");
    }

    @Test
    void validatesIdentityRs256MachineTokensAndAudience() throws Exception {
        Instant now = Instant.now();
        String token = rs256Token(AUDIENCE, now.minusSeconds(5), now.plusSeconds(300));
        Jwt decoded = decoder.decode(token);
        assertThat(decoded.getIssuer().toString()).isEqualTo(ISSUER);
        assertThat(decoded.getAudience()).containsExactly(AUDIENCE);
        assertThat(decoded.getClaimAsString("scope")).isEqualTo("matching.read");
    }

    @Test
    void rejectsRs256TokenWithWrongAudience() throws Exception {
        Instant now = Instant.now();
        String token = rs256Token("another-service", now.minusSeconds(5), now.plusSeconds(300));
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(org.springframework.security.oauth2.jwt.JwtException.class);
    }

    @Test
    void rejectsHs256SecretShorterThanThirtyTwoBytes() {
        String shortSecret = Base64.getEncoder().encodeToString("short".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> config.quotationJwtSecretKey(shortSecret))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private String rs256Token(String audience, Instant issuedAt, Instant expiresAt) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("quotation-service")
                .issuer(ISSUER)
                .audience(audience)
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .claim("client_id", "quotation-service")
                .claim("scope", "matching.read")
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(rsaKey.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(rsaKey.toPrivateKey()));
        return jwt.serialize();
    }
}
