package com.fixforward.quotation.config;

import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

@Configuration
public class JwtConfig {
    @Bean
    SecretKey quotationJwtSecretKey(@Value("${JWT_SECRET:}") String encodedSecret) {
        if (encodedSecret == null || encodedSecret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET must be configured for customer/provider token validation");
        }
        byte[] decoded = Base64.getDecoder().decode(encodedSecret);
        if (decoded.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must decode to at least 32 bytes");
        }
        return new SecretKeySpec(decoded, "HmacSHA256");
    }

    @Bean
    JwtDecoder quotationJwtDecoder(
            SecretKey quotationJwtSecretKey,
            @Value("${fixforward.jwt.jwk-set-uri}") String jwksUri,
            @Value("${fixforward.jwt.issuer}") String issuer,
            @Value("${fixforward.jwt.internal-audience:fixforward-internal-services}") String audience) {
        JwtDecoder customerDecoder = NimbusJwtDecoder.withSecretKey(quotationJwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256).build();

        NimbusJwtDecoder machineDecoder = NimbusJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256).build();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt ->
                jwt.getAudience() != null && jwt.getAudience().contains(audience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(
                                new OAuth2Error("invalid_token", "Invalid internal-service audience", null));
        machineDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), audienceValidator));

        return token -> {
            final String algorithm;
            try {
                algorithm = SignedJWT.parse(token).getHeader().getAlgorithm().getName();
            } catch (java.text.ParseException exception) {
                throw new JwtException("Invalid JWT compact serialization", exception);
            }
            return switch (algorithm) {
                case "HS256" -> customerDecoder.decode(token);
                case "RS256" -> machineDecoder.decode(token);
                default -> throw new JwtException("Unsupported JWT signing algorithm");
            };
        };
    }
}
