package edu.css3008.purchase.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Token settings from yaml (app.jwt). A secret shorter than 32 characters stops the startup.
 */
@Validated
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        @NotBlank @Size(min = 32, message = "must be at least 32 characters") String secret,
        @NotBlank String issuer,
        @NotNull Duration lifetime) {

    @Override
    public String toString() {
        return "JwtProperties[secret=<hidden>, issuer=" + issuer + ", lifetime=" + lifetime + "]";
    }
}
