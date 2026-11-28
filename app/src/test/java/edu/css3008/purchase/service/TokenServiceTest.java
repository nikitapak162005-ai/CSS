package edu.css3008.purchase.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import edu.css3008.purchase.config.JwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * No web layer and no mocks: sign a token, then read it back with the same secret.
 */
class TokenServiceTest {
    private static final String SECRET = "test-secret-at-least-32-bytes-long!!";
    private final SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");

    @Test
    void issuedTokenCarriesUserRoleIssuerAndExpiry() {
        TokenService tokens = tokenService("purchases");
        String token = tokens.issue(UsernamePasswordAuthenticationToken.authenticated(
                "aliya", null, List.of(new SimpleGrantedAuthority("ROLE_REQUESTER"))));

        Jwt jwt = decoder("purchases").decode(token);

        assertEquals("aliya", jwt.getSubject());
        assertEquals(List.of("REQUESTER"), jwt.getClaimAsStringList("roles"));
        assertEquals("purchases", jwt.getClaimAsString("iss"));
        assertEquals("HS256", jwt.getHeaders().get("alg"));
        assertNotNull(jwt.getExpiresAt());
        assertTrue(jwt.getExpiresAt().isAfter(Instant.now()));
        assertEquals(Duration.ofMinutes(15), Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));
        assertEquals(900, tokens.lifetimeSeconds());
        assertFalse(jwt.getClaims().containsKey("password"));
    }

    @Test
    void tokenFromAnotherProductIsRejected() {
        String helpdeskToken = tokenService("helpdesk").issue(UsernamePasswordAuthenticationToken.authenticated(
                "aliya", null, List.of(new SimpleGrantedAuthority("ROLE_APPROVER"))));

        assertThrows(JwtException.class, () -> decoder("purchases").decode(helpdeskToken));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        SecretKey otherKey = new SecretKeySpec(
                "another-secret-of-at-least-32-bytes!".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        TokenService otherTokens = new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(otherKey)),
                new JwtProperties("another-secret-of-at-least-32-bytes!", "purchases", Duration.ofMinutes(15)));
        String forged = otherTokens.issue(UsernamePasswordAuthenticationToken.authenticated(
                "aliya", null, List.of(new SimpleGrantedAuthority("ROLE_APPROVER"))));

        assertThrows(JwtException.class, () -> decoder("purchases").decode(forged));
    }

    private TokenService tokenService(String issuer) {
        return new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(key)),
                new JwtProperties(SECRET, issuer, Duration.ofMinutes(15)));
    }

    private JwtDecoder decoder(String issuer) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }
}
