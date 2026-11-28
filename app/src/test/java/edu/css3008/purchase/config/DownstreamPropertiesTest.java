package edu.css3008.purchase.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class DownstreamPropertiesTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ValidationAutoConfiguration.class, RestClientAutoConfiguration.class))
            .withUserConfiguration(DownstreamConfiguration.class);

    @Test
    void baseUrlAndTimeoutComeFromConfiguration() {
        context.withPropertyValues("app.downstream.base-url=http://approvals.test:7070",
                        "app.downstream.timeout=750ms")
                .run(started -> {
                    DownstreamProperties downstream = started.getBean(DownstreamProperties.class);
                    assertEquals(URI.create("http://approvals.test:7070"), downstream.baseUrl());
                    assertEquals(Duration.ofMillis(750), downstream.timeout());
                    assertNotNull(started.getBean("approvalRestClient", RestClient.class));
                });
    }

    @Test
    void startupFailsWhenTheBaseUrlIsMissing() {
        context.withPropertyValues("app.downstream.timeout=2s")
                .run(started -> assertNotNull(started.getStartupFailure()));
    }
}
