package com.forthestreets.venueservice.repository;

import com.forthestreets.venueservice.domain.Venue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Spatial access to venues.
 *
 * <p><b>Why the ::geography casts repeat.</b> {@code idx_venues_location_geography}
 * is a functional GiST index built on {@code (location::geography)}. The planner
 * only uses a functional index when the query expression matches it character for
 * character, so every predicate below casts the same way rather than binding a
 * pre-cast parameter or hiding the origin in a CTE.
 *
 * <p><b>Why {@code <->} and not {@code ORDER BY ST_Distance(...)}.</b> The KNN
 * operator lets the same GiST index return rows already in distance order, so
 * {@code LIMIT} stops the scan early instead of sorting the whole result set.
 */
@Repository
public interface VenueRepository extends JpaRepository<Venue, Long> {

    /**
     * Venues within {@code radiusInMeters} of the origin, nearest first.
     */
    @Query(value = """
            SELECT v.id             AS "id",
                   v.name           AS "name",
                   v.address        AS "address",
                   ST_Y(v.location) AS "latitude",
                   ST_X(v.location) AS "longitude",
                   v.time_zone      AS "timeZone",
                   ST_Distance(
                       v.location::geography,
                       ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
                   )                AS "distanceMeters"
            FROM venues v
            WHERE ST_DWithin(
                      v.location::geography,
                      ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
                      :radiusInMeters
                  )
            ORDER BY v.location::geography <-> ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
            LIMIT :limit OFFSET :offset
            """, nativeQuery = true)
    List<NearbyVenueProjection> findVenuesNearby(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusInMeters") double radiusInMeters,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    /**
     * The query FTS exists to answer: venues within the radius that have at least
     * one special running at {@code now}, nearest first.
     *
     * <p>The EXISTS sub-select is index-backed by {@code idx_events_live} and stops
     * at the first matching row per venue, so a venue with forty specials costs
     * the same as one with a single special.
     */
    @Query(value = """
            SELECT v.id             AS "id",
                   v.name           AS "name",
                   v.address        AS "address",
                   ST_Y(v.location) AS "latitude",
                   ST_X(v.location) AS "longitude",
                   v.time_zone      AS "timeZone",
                   ST_Distance(
                       v.location::geography,
                       ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
                   )                AS "distanceMeters"
            FROM venues v
            WHERE ST_DWithin(
                      v.location::geography,
                      ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography,
                      :radiusInMeters
                  )
              AND EXISTS (
                      SELECT 1
                      FROM events e
                      WHERE e.venue_id   = v.id
                        AND e.start_time <= :now
                        AND e.end_time   >= :now
                        AND (e.is_active IS NULL OR e.is_active = TRUE)
                  )
            ORDER BY v.location::geography <-> ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography
            LIMIT :limit OFFSET :offset
            """, nativeQuery = true)
    List<NearbyVenueProjection> findVenuesNearbyWithLiveSpecials(
            @Param("latitude") double latitude,
            @Param("longitude") double longitude,
            @Param("radiusInMeters") double radiusInMeters,
            @Param("now") Instant now,
            @Param("limit") int limit,
            @Param("offset") int offset
    );
}
