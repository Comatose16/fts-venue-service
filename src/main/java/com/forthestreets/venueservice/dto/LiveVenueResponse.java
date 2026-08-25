package com.forthestreets.venueservice.dto;

import java.util.List;

/**
 * A nearby venue together with everything it has running right now.
 *
 * <p>This is the payload the FTS map and list views are built from: one venue,
 * one card, its distance, and the specials a customer could walk in and order.
 */
public record LiveVenueResponse(
        Long id,
        String name,
        String address,
        Double latitude,
        Double longitude,
        String timeZone,
        double distanceMeters,
        double distanceMiles,
        List<SpecialResponse> specials
) {}
