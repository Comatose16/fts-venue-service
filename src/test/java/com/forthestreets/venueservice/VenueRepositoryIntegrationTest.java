package com.forthestreets.venueservice;

import com.forthestreets.venueservice.domain.Event;
import com.forthestreets.venueservice.domain.HappyHour;
import com.forthestreets.venueservice.domain.Venue;
import com.forthestreets.venueservice.repository.EventRepository;
import com.forthestreets.venueservice.repository.NearbyVenueProjection;
import com.forthestreets.venueservice.repository.VenueRepository;
import com.forthestreets.venueservice.util.GeometryUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static com.forthestreets.venueservice.util.GeometryUtils.milesToMeters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@Transactional // Automatically rolls back transaction after each test, keeping the database clean
@DisplayName("Venue Repository Integration Tests (PostGIS Container)")
class VenueRepositoryIntegrationTest extends BaseIntegrationTest {

    public static final double INTUIT_DOME_LAT = 33.9456;

    public static final double INTUIT_DOME_LNG = -118.3418;

    public static final double THREE_WEAVERS_LAT = 33.9678;

    public static final double THREE_WEAVERS_LNG = -118.3734;

    private static final int LIMIT = 50;

    private static final int OFFSET = 0;

    @Autowired
    private VenueRepository venueRepository;

    @Autowired
    private EventRepository eventRepository;

    // JTS Geometry Factory utilizing World Geodetic System (SRID 4326) coordinates
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);

    private Venue threeWeavers;
    private Venue miracleTheater;
    private Venue dockweilerBeach;

    @BeforeEach
    void setUp() {
        eventRepository.deleteAllInBatch();
        venueRepository.deleteAllInBatch();

        // Three Weavers Brewing — 2.37 miles from the Intuit Dome
        threeWeavers = new Venue();
        threeWeavers.setName("Three Weavers Brewing Company");
        threeWeavers.setAddress("1005 W Manchester Blvd, Inglewood, CA 90301");
        threeWeavers.setLocation(createPoint(THREE_WEAVERS_LAT, THREE_WEAVERS_LNG));
        venueRepository.save(threeWeavers);

        // The Miracle Theater — 1.29 miles from the Intuit Dome
        miracleTheater = new Venue();
        miracleTheater.setName("The Miracle Theater");
        miracleTheater.setAddress("226 S Market St, Inglewood, CA 90301");
        miracleTheater.setLocation(createPoint(33.9617, -118.3533));
        venueRepository.save(miracleTheater);

        // Dockweiler Beach — 5.84 miles from the Intuit Dome
        dockweilerBeach = new Venue();
        dockweilerBeach.setName("Dockweiler Beach");
        dockweilerBeach.setAddress("12001 Vista Del Mar, Playa Del Rey, CA 90293");
        dockweilerBeach.setLocation(createPoint(33.9366, -118.4431));
        venueRepository.save(dockweilerBeach);
    }

    @Test
    @DisplayName("Precision Check: Validate offline mathematical distances against WGS84 standards")
    void shouldVerifyExactGeodeticCoordinatesWithJsr385() {

        double distanceInMiles = GeometryUtils.calculateHaversineDistance(
                INTUIT_DOME_LAT, INTUIT_DOME_LNG,
                THREE_WEAVERS_LAT, THREE_WEAVERS_LNG
        ).to(GeometryUtils.MILE).getValue().doubleValue();

        // Target check: ~2.37 miles. We assert with a precision margin of 0.05 miles
        assertThat(distanceInMiles)
                .as("Validate mathematical distance matches offline geographical expectations")
                .isCloseTo(2.37, within(0.05));
    }

    /**
     * Three Weavers is 2.37 miles (included), Miracle Theater 1.29 (included),
     * Dockweiler Beach 5.84 (excluded).
     */
    @Test
    @DisplayName("ST_DWithin: Should find closest venues within a narrow 2.5 mile radius")
    void shouldFindVenuesWithinNarrowMileRadius() {
        List<NearbyVenueProjection> nearbyVenues = findNearby(2.5);

        assertThat(nearbyVenues)
                .hasSize(2)
                .extracting(NearbyVenueProjection::getName)
                .containsExactlyInAnyOrder("Three Weavers Brewing Company", "The Miracle Theater");
    }

    /**
     * The positive control the suite was missing. A query that silently applied
     * too tight a radius would still pass every "these two came back" assertion —
     * this one only passes if the far venue is genuinely reachable.
     */
    @Test
    @DisplayName("ST_DWithin: Should reach the outer venue once the radius is wide enough")
    void shouldIncludeFarVenueWithinSevenMileRadius() {
        List<NearbyVenueProjection> nearbyVenues = findNearby(7.0);

        assertThat(nearbyVenues)
                .hasSize(3)
                .extracting(NearbyVenueProjection::getName)
                .contains("Dockweiler Beach");
    }

    @Test
    @DisplayName("ST_DWithin: Should exclude the outer venue at 5 miles, just inside its 5.84")
    void shouldExcludeFarVenueWithinFiveMileRadius() {
        List<NearbyVenueProjection> nearbyVenues = findNearby(5.0);

        assertThat(nearbyVenues)
                .extracting(NearbyVenueProjection::getName)
                .doesNotContain("Dockweiler Beach");
    }

    @Test
    @DisplayName("KNN ordering: Results come back nearest first, with distance attached")
    void shouldReturnVenuesOrderedByDistanceWithDistanceAttached() {
        List<NearbyVenueProjection> nearbyVenues = findNearby(7.0);

        assertThat(nearbyVenues)
                .extracting(NearbyVenueProjection::getName)
                .containsExactly("The Miracle Theater", "Three Weavers Brewing Company", "Dockweiler Beach");

        // PostGIS measures on the WGS84 spheroid, the Haversine helper on a sphere.
        // They agree to roughly 0.3%, so leave the margin generous.
        assertThat(GeometryUtils.metersToMiles(nearbyVenues.getFirst().getDistanceMeters()))
                .isCloseTo(1.29, within(0.05));
    }

    @Test
    @DisplayName("Paging: limit and offset walk the distance-ordered result set")
    void shouldPageThroughVenuesInDistanceOrder() {
        List<NearbyVenueProjection> firstPage = venueRepository.findVenuesNearby(
                INTUIT_DOME_LAT, INTUIT_DOME_LNG, milesToMeters(7.0), 1, 0);
        List<NearbyVenueProjection> secondPage = venueRepository.findVenuesNearby(
                INTUIT_DOME_LAT, INTUIT_DOME_LNG, milesToMeters(7.0), 1, 1);

        assertThat(firstPage).extracting(NearbyVenueProjection::getName)
                .containsExactly("The Miracle Theater");
        assertThat(secondPage).extracting(NearbyVenueProjection::getName)
                .containsExactly("Three Weavers Brewing Company");
    }

    @Test
    @DisplayName("Live specials: Only venues with a special running at the given instant come back")
    void shouldReturnOnlyVenuesWithSpecialsActiveNow() {
        Instant now = Instant.now();

        // Miracle Theater: live right now.
        eventRepository.save(new HappyHour(
                "Matinee Hour", "Half price drafts before the show",
                now.minusSeconds(3600), now.plusSeconds(3600),
                miracleTheater, "$4 Drafts", "$6 Nachos"));

        // Three Weavers: ended three hours ago.
        eventRepository.save(new HappyHour(
                "Yesterday's Hour", "Should not appear",
                now.minusSeconds(21600), now.minusSeconds(10800),
                threeWeavers, "$1 Beers", null));

        List<NearbyVenueProjection> live = venueRepository.findVenuesNearbyWithLiveSpecials(
                INTUIT_DOME_LAT, INTUIT_DOME_LNG, milesToMeters(7.0), now, LIMIT, OFFSET);

        assertThat(live)
                .hasSize(1)
                .extracting(NearbyVenueProjection::getName)
                .containsExactly("The Miracle Theater");
    }

    @Test
    @DisplayName("Live specials: The venue's zone comes back with it so hours can be rendered locally")
    void shouldReturnVenueTimeZoneAlongsideLiveSpecials() {
        Instant now = Instant.now();

        eventRepository.save(new HappyHour(
                "Matinee Hour", "Half price drafts",
                now.minusSeconds(600), now.plusSeconds(600),
                miracleTheater, "$4 Drafts", null));

        List<NearbyVenueProjection> live = venueRepository.findVenuesNearbyWithLiveSpecials(
                INTUIT_DOME_LAT, INTUIT_DOME_LNG, milesToMeters(7.0), now, LIMIT, OFFSET);

        assertThat(live.getFirst().getTimeZone()).isEqualTo("America/Los_Angeles");
    }

    @Test
    @DisplayName("Instants survive the round trip through TIMESTAMPTZ unchanged")
    void shouldRoundTripInstantsThroughTimestamptz() {
        Instant start = Instant.parse("2026-08-24T23:00:00Z");
        Instant end = Instant.parse("2026-08-25T02:00:00Z");

        HappyHour saved = eventRepository.save(new HappyHour(
                "Fixed Window", "Anchored to an absolute instant",
                start, end, miracleTheater, "$4 Drafts", null));

        List<Event> active = eventRepository.findAllActiveEventsAt(Instant.parse("2026-08-25T00:30:00Z"));

        assertThat(active).extracting(Event::getId).contains(saved.getId());
        assertThat(active.getFirst().getStartTime()).isEqualTo(start);
        assertThat(active.getFirst().getEndTime()).isEqualTo(end);
        assertThat(eventRepository.findAllActiveEventsAt(Instant.parse("2026-08-25T03:00:00Z"))).isEmpty();
    }

    private List<NearbyVenueProjection> findNearby(double radiusInMiles) {
        return venueRepository.findVenuesNearby(
                INTUIT_DOME_LAT, INTUIT_DOME_LNG, milesToMeters(radiusInMiles), LIMIT, OFFSET);
    }

    /**
     * Helper to wrap raw coordinates into a standardized geographic JTS Point.
     * Note: JTS coordinates accept inputs in (X, Y) order which equates to (Longitude, Latitude).
     */
    private Point createPoint(double latitude, double longitude) {
        Point point = geometryFactory.createPoint(new Coordinate(longitude, latitude));
        point.setSRID(4326);
        return point;
    }
}
