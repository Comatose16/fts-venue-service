package com.forthestreets.venueservice.service;

import com.forthestreets.venueservice.domain.Event;
import com.forthestreets.venueservice.domain.Special;
import com.forthestreets.venueservice.domain.HappyHour;
import com.forthestreets.venueservice.domain.Venue;
import com.forthestreets.venueservice.dto.LiveVenueResponse;
import com.forthestreets.venueservice.dto.NearbyVenueResponse;
import com.forthestreets.venueservice.dto.VenueRequest;
import com.forthestreets.venueservice.dto.VenueResponse;
import com.forthestreets.venueservice.exception.VenueNotFoundException;
import com.forthestreets.venueservice.repository.EventRepository;
import com.forthestreets.venueservice.repository.NearbyVenueProjection;
import com.forthestreets.venueservice.repository.VenueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DefaultVenueServiceTest {

    public static final int GPS_COORDINATE_PROJECTION = 4326;

    /** 2026-08-24T23:30:00Z — 4:30 PM in Los Angeles, mid happy hour. */
    private static final Instant NOW = Instant.parse("2026-08-24T23:30:00Z");

    private static final double INTUIT_DOME_LAT = 33.9456;
    private static final double INTUIT_DOME_LNG = -118.3418;
    private static final int DEFAULT_LIMIT = 50;
    private static final int DEFAULT_OFFSET = 0;

    @Mock
    private VenueRepository venueRepository;

    @Mock
    private EventRepository eventRepository;

    private DefaultVenueService venueService;

    private GeometryFactory geometryFactory;

    @BeforeEach
    void setUp() {
        // SRID 4326 is standard GPS coordinates projection
        geometryFactory = new GeometryFactory(new PrecisionModel(), GPS_COORDINATE_PROJECTION);

        // A pinned clock, so "what's live right now" is a deterministic question.
        Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
        venueService = new DefaultVenueService(venueRepository, eventRepository, fixedClock);
    }

    @Nested
    @DisplayName("Create Venue Tests")
    class CreateVenueTests {

        @Test
        @DisplayName("Success: Should save and map valid VenueRequest to a spatial Point structure")
        void shouldCreateVenueSuccessfully() {
            VenueRequest request = new VenueRequest("The Miracle Theater", "Inglewood, CA", 33.9617, -118.3533);
            Point locationPoint = geometryFactory.createPoint(new Coordinate(-118.3533, 33.9617));

            Venue savedVenue = new Venue();
            savedVenue.setId(10L);
            savedVenue.setName(request.name());
            savedVenue.setAddress(request.address());
            savedVenue.setLocation(locationPoint);

            when(venueRepository.save(any(Venue.class))).thenReturn(savedVenue);

            VenueResponse response = venueService.createVenue(request);

            assertThat(response).isNotNull();
            assertThat(response.id()).isEqualTo(10L);
            assertThat(response.name()).isEqualTo("The Miracle Theater");
            assertThat(response.latitude()).isEqualTo(33.9617);
            assertThat(response.longitude()).isEqualTo(-118.3533);
            assertThat(response.timeZone()).isEqualTo("America/Los_Angeles");
            verify(venueRepository, times(1)).save(any(Venue.class));
        }
    }

    @Nested
    @DisplayName("Get Venue By ID Tests")
    class GetVenueByIdTests {

        @Test
        @DisplayName("Success: Should return correct VenueResponse when matching database record exists")
        void shouldReturnVenueWhenExists() {
            Long venueId = 42L;
            Point locationPoint = geometryFactory.createPoint(new Coordinate(-118.3734, 33.9678));
            Venue venue = new Venue();
            venue.setId(venueId);
            venue.setName("Three Weavers Brewing");
            venue.setAddress("Inglewood");
            venue.setLocation(locationPoint);

            when(venueRepository.findById(venueId)).thenReturn(Optional.of(venue));

            VenueResponse response = venueService.getVenueById(venueId);

            assertThat(response).isNotNull();
            assertThat(response.id()).isEqualTo(venueId);
            assertThat(response.name()).isEqualTo("Three Weavers Brewing");
            assertThat(response.latitude()).isEqualTo(33.9678);
            assertThat(response.longitude()).isEqualTo(-118.3734);
        }

        @Test
        @DisplayName("Exception: Should throw custom VenueNotFoundException when database ID is invalid")
        void shouldThrowExceptionWhenVenueNotFound() {

            Long venueId = 999L;
            when(venueRepository.findById(venueId)).thenReturn(Optional.empty());


            assertThatThrownBy(() -> venueService.getVenueById(venueId))
                    .isInstanceOf(VenueNotFoundException.class)
                    .hasMessageContaining("Venue with ID " + venueId + " could not be found");

            verify(venueRepository, times(1)).findById(venueId);
        }
    }

    @Nested
    @DisplayName("Nearby Venues Spatial Query Tests")
    class NearbyVenuesTests {

        @Test
        @DisplayName("Success: Should map projections to responses and convert distance to miles")
        void shouldReturnNearbyVenues() {
            double radiusInMeters = 5000.0;

            // 3701.49m ≈ 2.3 miles
            when(venueRepository.findVenuesNearby(
                    INTUIT_DOME_LAT, INTUIT_DOME_LNG, radiusInMeters, DEFAULT_LIMIT, DEFAULT_OFFSET))
                    .thenReturn(List.of(projection(1L, "Close Spot", 33.9617, -118.3533, 3701.49)));

            List<NearbyVenueResponse> response = venueService.getVenuesNearby(
                    INTUIT_DOME_LAT, INTUIT_DOME_LNG, radiusInMeters, DEFAULT_LIMIT, DEFAULT_OFFSET);

            assertThat(response).hasSize(1);
            assertThat(response.getFirst().name()).isEqualTo("Close Spot");
            assertThat(response.getFirst().latitude()).isEqualTo(33.9617);
            assertThat(response.getFirst().longitude()).isEqualTo(-118.3533);
            assertThat(response.getFirst().distanceMeters()).isEqualTo(3701.5);
            assertThat(response.getFirst().distanceMiles()).isCloseTo(2.3, within(0.05));
        }

        @Test
        @DisplayName("Success: Should return empty list when no venues sit inside coordinates range boundary")
        void shouldReturnEmptyListWhenNoVenuesNearby() {
            double radiusInMeters = 5000.0;

            when(venueRepository.findVenuesNearby(anyDouble(), anyDouble(), anyDouble(), anyInt(), anyInt()))
                    .thenReturn(Collections.emptyList());

            List<NearbyVenueResponse> response = venueService.getVenuesNearby(
                    INTUIT_DOME_LAT, INTUIT_DOME_LNG, radiusInMeters, DEFAULT_LIMIT, DEFAULT_OFFSET);

            assertThat(response).isEmpty();
        }
    }

    @Nested
    @DisplayName("Live Specials Discovery Tests")
    class LiveVenuesTests {

        @Test
        @DisplayName("Success: Should nest each venue's live specials and render hours in the venue's own zone")
        void shouldNestLiveSpecialsUnderTheirVenue() {
            double radiusInMeters = 5000.0;

            when(venueRepository.findVenuesNearbyWithLiveSpecials(
                    INTUIT_DOME_LAT, INTUIT_DOME_LNG, radiusInMeters, NOW, DEFAULT_LIMIT, DEFAULT_OFFSET))
                    .thenReturn(List.of(projection(1L, "The Nile Bar", 33.9617, -118.3533, 1200.0)));

            Venue nile = new Venue();
            nile.setId(1L);
            nile.setName("The Nile Bar");

            // 4:00 PM – 7:00 PM Pacific on the pinned day.
            HappyHour happyHour = new HappyHour(
                    "Market Street After-Work Specials", "$2 off drafts",
                    Instant.parse("2026-08-24T23:00:00Z"), Instant.parse("2026-08-25T02:00:00Z"),
                    nile, "$3 Draft Beers", "$5 Cheeseburgers");
            happyHour.setId(100L);

            when(eventRepository.findActiveEventsForVenues(List.of(1L), NOW))
                    .thenReturn(List.<Event>of(happyHour));

            List<LiveVenueResponse> response = venueService.getLiveVenuesNearby(
                    INTUIT_DOME_LAT, INTUIT_DOME_LNG, radiusInMeters, DEFAULT_LIMIT, DEFAULT_OFFSET);

            assertThat(response).hasSize(1);
            LiveVenueResponse venue = response.getFirst();
            assertThat(venue.name()).isEqualTo("The Nile Bar");
            assertThat(venue.specials()).hasSize(1);

            var special = venue.specials().getFirst();
            assertThat(special.type()).isEqualTo("HAPPY_HOUR");
            assertThat(special.drinkSpecials()).isEqualTo("$3 Draft Beers");
            assertThat(special.foodSpecials()).isEqualTo("$5 Cheeseburgers");
            assertThat(special.conditions()).isNull();

            // The whole point of storing instants plus a venue zone: 23:00Z renders
            // as the 4:00 PM that is actually printed on the venue's door.
            assertThat(special.localStartTime()).isEqualTo("4:00 PM");
            assertThat(special.localEndTime()).isEqualTo("7:00 PM");
        }

        @Test
        @DisplayName("Success: A Special with no fine print maps its subtype copy as null")
        void shouldMapSpecialWithoutSubtypeCopy() {
            double radiusInMeters = 5000.0;

            when(venueRepository.findVenuesNearbyWithLiveSpecials(
                    anyDouble(), anyDouble(), anyDouble(), any(Instant.class), anyInt(), anyInt()))
                    .thenReturn(List.of(projection(2L, "Three Weavers", 33.9309, -118.3374, 800.0)));

            Venue weavers = new Venue();
            weavers.setId(2L);

            Special kegSpecial = new Special(
                    "Game Day IPA Pint Special", "While the keg lasts",
                    NOW.minusSeconds(1800), NOW.plusSeconds(2700), weavers, null);
            kegSpecial.setId(200L);

            when(eventRepository.findActiveEventsForVenues(List.of(2L), NOW))
                    .thenReturn(List.<Event>of(kegSpecial));

            List<LiveVenueResponse> response = venueService.getLiveVenuesNearby(
                    INTUIT_DOME_LAT, INTUIT_DOME_LNG, radiusInMeters, DEFAULT_LIMIT, DEFAULT_OFFSET);

            var special = response.getFirst().specials().getFirst();
            assertThat(special.type()).isEqualTo("SPECIAL");
            assertThat(special.drinkSpecials()).isNull();
            assertThat(special.foodSpecials()).isNull();
            assertThat(special.conditions()).isNull();
        }

        @Test
        @DisplayName("Success: Should short-circuit without a second query when no venues match")
        void shouldSkipEventLookupWhenNoVenuesMatch() {
            when(venueRepository.findVenuesNearbyWithLiveSpecials(
                    anyDouble(), anyDouble(), anyDouble(), any(Instant.class), anyInt(), anyInt()))
                    .thenReturn(Collections.emptyList());

            List<LiveVenueResponse> response = venueService.getLiveVenuesNearby(
                    INTUIT_DOME_LAT, INTUIT_DOME_LNG, 5000.0, DEFAULT_LIMIT, DEFAULT_OFFSET);

            assertThat(response).isEmpty();
            verifyNoInteractions(eventRepository);
        }
    }

    @Nested
    @DisplayName("Update Venue Tests")
    class UpdateVenueTests {

        @Test
        @DisplayName("Success: Should update entity fields and recalculate spatial coordinates point successfully")
        void shouldUpdateVenueSuccessfully() {
            Long venueId = 5L;
            VenueRequest updateRequest = new VenueRequest("Updated Name", "New Road, CA", 34.0, -118.0);

            Point oldLocation = geometryFactory.createPoint(new Coordinate(-118.5, 33.5));
            Venue existingVenue = new Venue();
            existingVenue.setId(venueId);
            existingVenue.setName("Old Name");
            existingVenue.setAddress("Old Road");
            existingVenue.setLocation(oldLocation);

            when(venueRepository.findById(venueId)).thenReturn(Optional.of(existingVenue));

            VenueResponse response = venueService.updateVenue(venueId, updateRequest);

            assertThat(response).isNotNull();
            assertThat(response.name()).isEqualTo("Updated Name");
            assertThat(response.latitude()).isEqualTo(34.0);
            assertThat(response.longitude()).isEqualTo(-118.0);
        }
    }

    @Nested
    @DisplayName("Delete Venue Tests")
    class DeleteVenueTests {

        @Test
        @DisplayName("Success: Should trigger repository deletion sequence when ID exists in DB")
        void shouldDeleteVenueSuccessfully() {
            Long idToDelete = 15L;
            when(venueRepository.existsById(idToDelete)).thenReturn(true);
            doNothing().when(venueRepository).deleteById(idToDelete);

            venueService.deleteVenue(idToDelete);

            verify(venueRepository, times(1)).deleteById(idToDelete);
        }

        @Test
        @DisplayName("Exception: Should raise VenueNotFoundException during deletion if ID does not exist")
        void shouldThrowExceptionWhenDeletingNonexistentVenue() {
            Long badId = 999L;
            when(venueRepository.existsById(badId)).thenReturn(false);

            assertThatThrownBy(() -> venueService.deleteVenue(badId))
                    .isInstanceOf(VenueNotFoundException.class)
                    .hasMessageContaining(String.format("Venue with ID %d could not be found", badId));

            verify(venueRepository, never()).deleteById(anyLong());
        }
    }

    /**
     * A plain stand-in for the Spring Data interface projection.
     *
     * <p>Cheaper to read than six Mockito stubs per venue, and it fails to compile
     * if the projection interface changes shape — which is the point.
     */
    private static NearbyVenueProjection projection(Long id, String name,
                                                    double latitude, double longitude,
                                                    double distanceMeters) {
        return new NearbyVenueProjection() {
            @Override public Long getId() { return id; }
            @Override public String getName() { return name; }
            @Override public String getAddress() { return name + " address"; }
            @Override public Double getLatitude() { return latitude; }
            @Override public Double getLongitude() { return longitude; }
            @Override public String getTimeZone() { return ZoneId.of("America/Los_Angeles").getId(); }
            @Override public Double getDistanceMeters() { return distanceMeters; }
        };
    }
}
