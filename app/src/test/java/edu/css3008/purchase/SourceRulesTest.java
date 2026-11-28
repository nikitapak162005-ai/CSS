package edu.css3008.purchase;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reads the main source files as text, the same way a reviewer would search them.
 */
class SourceRulesTest {
    private static final Path APP_SOURCES = Path.of("src", "main", "java");
    private static final Path DOMAIN_SOURCES = Path.of("..", "domain", "src", "main", "java");

    @Test
    void javaSourcesContainNoConnectionAddresses() throws IOException {
        assertEquals(List.of(), filesContaining(APP_SOURCES, "jdbc:postgresql", "http://", "https://"));
        assertEquals(List.of(), filesContaining(DOMAIN_SOURCES, "jdbc:postgresql", "http://", "https://"));
    }

    @Test
    void domainHasNoSpringWebOrValidationTypes() throws IOException {
        assertEquals(List.of(), filesContaining(DOMAIN_SOURCES,
                "org.springframework", "ResponseEntity", "HttpStatus", "jakarta.validation", "jakarta.persistence"));
    }

    @Test
    void javaSourcesContainNoTokenSecretAndNoPlainPasswordStorage() throws IOException {
        PropertySource<?> dev = new YamlPropertySourceLoader()
                .load("dev", new ClassPathResource("application-dev.yaml")).get(0);
        String devSecret = String.valueOf(dev.getProperty("app.jwt.secret"));
        assertTrue(devSecret.length() >= 32, "The dev secret must have at least 32 characters");
        assertEquals(List.of(), filesContaining(APP_SOURCES, devSecret, "{noop}"));
    }

    private static List<Path> filesContaining(Path root, String... forbidden) throws IOException {
        assertTrue(Files.isDirectory(root), "Missing source folder " + root.toAbsolutePath());
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(file -> file.toString().endsWith(".java"))
                    .filter(file -> containsAny(file, forbidden))
                    .toList();
        }
    }

    private static boolean containsAny(Path file, String... forbidden) {
        try {
            String text = Files.readString(file);
            return Stream.of(forbidden).anyMatch(text::contains);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read " + file, failure);
        }
    }
}
