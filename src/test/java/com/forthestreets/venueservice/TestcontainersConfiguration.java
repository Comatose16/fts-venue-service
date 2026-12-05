package com.forthestreets.venueservice;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	public PostgreSQLContainer postgisContainer() {
		return new PostgreSQLContainer(
			DockerImageName.parse("imresamu/postgis:17-3.5-alpine")
				.asCompatibleSubstituteFor("postgres"));
	}
}
