package edu.css3008.purchase.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class JwtPropertiesTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(BindOnly.class);

    @Test
    void shortSecretStopsTheStartup() {
        context.withPropertyValues("app.jwt.secret=secret", "app.jwt.issuer=purchases", "app.jwt.lifetime=15m")
                .run(started -> assertNotNull(started.getStartupFailure()));
    }

    @Test
    void missingSecretStopsTheStartup() {
        context.withPropertyValues("app.jwt.issuer=purchases", "app.jwt.lifetime=15m")
                .run(started -> assertNotNull(started.getStartupFailure()));
    }

    @Test
    void longSecretBindsAndIsHiddenFromToString() {
        context.withPropertyValues("app.jwt.secret=a-classroom-secret-of-32-characters-or-more",
                        "app.jwt.issuer=purchases", "app.jwt.lifetime=15m")
                .run(started -> {
                    JwtProperties jwt = started.getBean(JwtProperties.class);
                    assertEquals("purchases", jwt.issuer());
                    assertEquals(Duration.ofMinutes(15), jwt.lifetime());
                    assertFalse(jwt.toString().contains("classroom"));
                });
    }

    @Configuration
    @EnableConfigurationProperties(JwtProperties.class)
    static class BindOnly {
    }
}
