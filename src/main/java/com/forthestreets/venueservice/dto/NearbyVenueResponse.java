package com.forthestreets.venueservice.dto;

/**
 * A venue returned by a spatial sweep, carrying its distance from the search
 * origin so the client can label and sort without recomputing anything.
 */
public record NearbyVenueResponse(
        Long id,
        String name,
        String address,
        Double latitude,
        Double longitude,
        String timeZone,
        double distanceMeters,
        double distanceMiles
) {}
