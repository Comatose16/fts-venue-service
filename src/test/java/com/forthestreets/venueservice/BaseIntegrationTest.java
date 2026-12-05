package com.forthestreets.venueservice;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.springframework.test.context.ActiveProfiles;

/**
 * 🐳 Base Integration Test Setup
 * Leverages Testcontainers with a PostGIS enabled Docker image.
 *
 * 🌟 SINGLETON CONTAINER PATTERN: By declaring the container statically and starting it
 * in a static initializer block, the same container instance is shared across all test files.
 * This prevents Docker recycle overhead, dropping test boot times from minutes to seconds.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
public abstract class BaseIntegrationTest {

    // Multi-arch PostGIS image (arm64 + amd64) matching our local/RDS PostgreSQL 17 + PostGIS 3.5 setup
    @Container
    protected static final PostgreSQLContainer postgisContainer =
            new PostgreSQLContainer(DockerImageName.parse("imresamu/postgis:17-3.5-alpine")
                    .asCompatibleSubstituteFor("postgres"))
                    .withDatabaseName("fts_test")
                    .withUsername("fts_test_user")
                    .withPassword("test_secret");

    static {
        // Start the container manually before Spring contexts initialize
        postgisContainer.start();
    }

    /**
     * Dynamically overrides application configuration properties on the fly,
     * pointing Spring Boot and Flyway to the random ephemeral port assigned by Docker.
     */
    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgisContainer::getJdbcUrl);
        registry.add("spring.datasource.username", postgisContainer::getUsername);
        registry.add("spring.datasource.password", postgisContainer::getPassword);

        // Ensure Hibernate validates the dynamically generated PostGIS schemas correctly
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
    }
}
