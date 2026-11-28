package com.forthestreets.venueservice.dto;

import java.time.Instant;

/**
 * One special that is running right now.
 *
 * <p>The window is published twice on purpose. {@code startTime} / {@code endTime}
 * are absolute instants for clients that do their own maths; {@code localStartTime}
 * / {@code localEndTime} are the same moments already rendered in the venue's own
 * zone, so a phone in a different time zone still shows the hours printed on the
 * venue's front door.
 */
public record SpecialResponse(
        Long id,
        String type,
        String title,
        String description,
        Instant startTime,
        Instant endTime,
        String localStartTime,
        String localEndTime,
        String drinkSpecials,
        String foodSpecials,
        String conditions,
        boolean active
) {}
