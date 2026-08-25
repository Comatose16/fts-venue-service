package com.forthestreets.venueservice.repository;

/**
 * Read model for the spatial sweeps.
 *
 * <p>Deliberately not the {@code Venue} entity: these queries need a computed
 * {@code distanceMeters} column that has no home on the entity, and the read
 * path has no business hydrating an events collection it is going to discard.
 *
 * <p>The native queries quote their column aliases ({@code AS "distanceMeters"})
 * so Postgres preserves the camel case these accessors are matched against.
 */
public interface NearbyVenueProjection {

    Long getId();

    String getName();

    String getAddress();

    Double getLatitude();

    Double getLongitude();

    String getTimeZone();

    /** Great-circle distance from the search origin, on the WGS84 spheroid. */
    Double getDistanceMeters();
}
