package edu.css3008.purchase.config;

import edu.css3008.purchase.support.IsolatedPostgres;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loads the full context with the dev profile. Only the database is moved to an isolated test schema.
 * No socket to the downstream port is opened.
 */
@SpringBootTest(classes = Application.class)
@ActiveProfiles("dev")
class DevProfileIT {
    @Autowired
    private DownstreamProperties downstream;
    @Autowired
    private Environment environment;

    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", IsolatedPostgres::url);
        registry.add("spring.datasource.username", IsolatedPostgres::username);
        registry.add("spring.datasource.password", IsolatedPostgres::password);
    }

    @Test
    void devProfileBindsTheLocalDownstreamSettings() {
        assertArrayEquals(new String[] {"dev"}, environment.getActiveProfiles());
        assertEquals(URI.create("http://localhost:9090"), downstream.baseUrl());
        assertEquals(Duration.ofSeconds(2), downstream.timeout());
    }

    @Test
    void devProfileFilePointsTheDatasourceAtLocalhost() throws IOException {
        PropertySource<?> dev = new YamlPropertySourceLoader()
                .load("dev", new ClassPathResource("application-dev.yaml")).get(0);
        assertTrue(String.valueOf(dev.getProperty("spring.datasource.url"))
                .startsWith("jdbc:postgresql://localhost:"));
        assertTrue(String.valueOf(dev.getProperty("spring.datasource.url")).endsWith("/css"));
        assertEquals("css", String.valueOf(dev.getProperty("spring.datasource.username")));
        assertEquals("dev", environment.getProperty("spring.profiles.default"));
    }
}
