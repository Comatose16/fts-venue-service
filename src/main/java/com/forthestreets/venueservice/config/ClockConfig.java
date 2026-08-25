package com.forthestreets.venueservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * "Now" is a dependency, not a static call.
 *
 * <p>Every time-window query in this service takes the current instant as a
 * bound parameter rather than leaning on the database's {@code CURRENT_TIMESTAMP}.
 * That keeps the answer independent of the database server's clock and zone,
 * and lets tests pin the clock to a fixed instant instead of racing it.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
