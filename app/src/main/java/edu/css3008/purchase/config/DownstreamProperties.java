package edu.css3008.purchase.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;

/**
 * Address and timeout of the downstream approval system, read from yaml (app.downstream).
 */
@Validated
@ConfigurationProperties(prefix = "app.downstream")
public record DownstreamProperties(@NotNull URI baseUrl, @NotNull Duration timeout) {
}
