package com.forthestreets.venueservice.service;

import com.forthestreets.venueservice.domain.Event;
import com.forthestreets.venueservice.domain.FlashDeal;
import com.forthestreets.venueservice.domain.HappyHour;
import com.forthestreets.venueservice.domain.Special;
import com.forthestreets.venueservice.domain.Venue;
import com.forthestreets.venueservice.dto.FlashDealRequest;
import com.forthestreets.venueservice.dto.HappyHourRequest;
import com.forthestreets.venueservice.dto.SpecialRequest;
import com.forthestreets.venueservice.dto.SpecialResponse;
import com.forthestreets.venueservice.exception.EventNotFoundException;
import com.forthestreets.venueservice.exception.VenueNotFoundException;
import com.forthestreets.venueservice.repository.EventRepository;
import com.forthestreets.venueservice.repository.VenueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("🗓️ Venue Event Service Tests")
class DefaultEventServiceTest {

    public static final int GPS_COORDINATE_PROJECTION = 4326;

    private static final Long VENUE_ID = 7L;
    private static final ZoneId LA = ZoneId.of("America/Los_Angeles");

    /** 4:00 PM on a September afternoon in Los Angeles — PDT, so UTC-7. */
    private static final LocalDateTime LOCAL_START = LocalDateTime.parse("2026-09-04T16:00:00");
    private static final LocalDateTime LOCAL_END = LocalDateTime.parse("2026-09-04T20:00:00");
    private static final Instant EXPECTED_START = Instant.parse("2026-09-04T23:00:00Z");
    private static final Instant EXPECTED_END = Instant.parse("2026-09-05T03:00:00Z");

    @Mock
    private VenueRepository venueRepository;

    @Mock
    private EventRepository eventRepository;

    private DefaultEventService eventService;
    private Venue venue;

    @BeforeEach
    void setUp() {
        GeometryFactory geometryFactory =
                new GeometryFactory(new PrecisionModel(), GPS_COORDINATE_PROJECTION);

        venue = new Venue(
                "The Nile Bar",
                "207 S Market St, Inglewood, CA 90301",
                geometryFactory.createPoint(new Coordinate(-118.353230, 33.961680)),
                LA);
        venue.setId(VENUE_ID);

        eventService = new DefaultEventService(venueRepository, eventRepository);
    }

    @Nested
    @DisplayName("Add Event Tests")
    class AddEventTests {

        @Test
        @DisplayName("Success: Wall-clock times are anchored using the venue's own zone")
        void shouldConvertLocalTimeUsingVenueZone() {
            when(venueRepository.findById(VENUE_ID)).thenReturn(Optional.of(venue));

            HappyHourRequest request = new HappyHourRequest(
                    "Market Street After-Work Specials",
                    "$2 off all local craft draft beers",
                    LOCAL_START, LOCAL_END,
                    "$3 Draft Beers", "$5 Cheeseburgers");

            SpecialResponse response = eventService.addEvent(VENUE_ID, request);

            // The whole point of taking LocalDateTime: 4pm in LA is a specific moment on Earth.
            assertThat(response.startTime()).isEqualTo(EXPECTED_START);
            assertThat(response.endTime()).isEqualTo(EXPECTED_END);

            // ...and it renders back as the hours printed on the venue's front door.
            assertThat(response.localStartTime()).isEqualTo("4:00 PM");
            assertThat(response.localEndTime()).isEqualTo("8:00 PM");

            assertThat(response.type()).isEqualTo(HappyHour.TYPE);
            assertThat(response.drinkSpecials()).isEqualTo("$3 Draft Beers");
            assertThat(response.foodSpecials()).isEqualTo("$5 Cheeseburgers");
        }

        @Test
        @DisplayName("Success: The event is attached through the aggregate root, not saved directly")
        void shouldAttachEventToVenue() {
            when(venueRepository.findById(VENUE_ID)).thenReturn(Optional.of(venue));

            eventService.addEvent(VENUE_ID, new SpecialRequest(
                    "Late Night Wings", "Half price wings after the fourth quarter",
                    LOCAL_START, LOCAL_END, "Dine-in only, with valid ID"));

            assertThat(venue.getEvents()).hasSize(1);

            Event attached = venue.getEvents().getFirst();
            assertThat(attached).isInstanceOf(Special.class);
            assertThat(attached.getVenue()).isSameAs(venue);
            assertThat(((Special) attached).getConditionDetails()).isEqualTo("Dine-in only, with valid ID");

            // Cascade persists it. Saving the event itself would bypass the aggregate.
            verify(eventRepository, never()).save(attached);

            // Flush is what assigns the id the response and Location header depend on.
            verify(venueRepository).flush();
        }

        @Test
        @DisplayName("Success: A flash deal with no 'active' flag defaults to live")
        void shouldDefaultFlashDealToActive() {
            when(venueRepository.findById(VENUE_ID)).thenReturn(Optional.of(venue));

            eventService.addEvent(VENUE_ID, new FlashDealRequest(
                    "Game Day IPA Pint Special", "Flash sale on Expatriate West Coast IPA",
                    LOCAL_START, LOCAL_END, null));

            FlashDeal deal = (FlashDeal) venue.getEvents().getFirst();
            assertThat(deal.isActive()).isTrue();
        }

        @Test
        @DisplayName("Success: An explicit 'active: false' pulls the deal without deleting it")
        void shouldHonourExplicitInactiveFlashDeal() {
            when(venueRepository.findById(VENUE_ID)).thenReturn(Optional.of(venue));

            eventService.addEvent(VENUE_ID, new FlashDealRequest(
                    "Pulled Deal", null, LOCAL_START, LOCAL_END, false));

            FlashDeal deal = (FlashDeal) venue.getEvents().getFirst();
            assertThat(deal.isActive()).isFalse();
        }

        @Test
        @DisplayName("Failure: An unknown venue is rejected before anything is built")
        void shouldRejectUnknownVenue() {
            when(venueRepository.findById(404L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> eventService.addEvent(404L, new HappyHourRequest(
                    "Orphan", null, LOCAL_START, LOCAL_END, null, null)))
                    .isInstanceOf(VenueNotFoundException.class)
                    .hasMessageContaining("404");

            verify(venueRepository, never()).flush();
        }
    }

    @Nested
    @DisplayName("Delete Event Tests")
    class DeleteEventTests {

        @Test
        @DisplayName("Success: Removing through the aggregate lets orphan removal issue the delete")
        void shouldRemoveEventFromVenue() {
            HappyHour happyHour = new HappyHour(
                    "Market Street After-Work Specials", null,
                    EXPECTED_START, EXPECTED_END, venue, "$3 Draft Beers", null);
            happyHour.setId(31L);
            venue.addEvent(happyHour);

            when(venueRepository.findById(VENUE_ID)).thenReturn(Optional.of(venue));

            eventService.deleteEvent(VENUE_ID, 31L);

            assertThat(venue.getEvents()).isEmpty();
            verify(eventRepository, never()).deleteById(31L);
        }

        @Test
        @DisplayName("Failure: An event id belonging to another venue is not found, not deleted")
        void shouldNotDeleteAnotherVenuesEvent() {
            HappyHour ours = new HappyHour("Ours", null, EXPECTED_START, EXPECTED_END, venue, null, null);
            ours.setId(31L);
            venue.addEvent(ours);

            when(venueRepository.findById(VENUE_ID)).thenReturn(Optional.of(venue));

            assertThatThrownBy(() -> eventService.deleteEvent(VENUE_ID, 99L))
                    .isInstanceOf(EventNotFoundException.class)
                    .hasMessageContaining("99");

            assertThat(venue.getEvents()).containsExactly(ours);
        }

        @Test
        @DisplayName("Failure: An unknown venue is a 404, not a null pointer")
        void shouldRejectDeleteForUnknownVenue() {
            when(venueRepository.findById(404L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> eventService.deleteEvent(404L, 31L))
                    .isInstanceOf(VenueNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("List Events Tests")
    class ListEventsTests {

        @Test
        @DisplayName("Success: Expired events are included and rendered in the venue's zone")
        void shouldListEveryEventIncludingExpired() {
            HappyHour expired = new HappyHour(
                    "Yesterday's Happy Hour", null,
                    Instant.parse("2026-09-03T23:00:00Z"), Instant.parse("2026-09-04T02:00:00Z"),
                    venue, "$1 Beers", null);
            expired.setId(1L);

            HappyHour upcoming = new HappyHour(
                    "Market Street After-Work Specials", null,
                    EXPECTED_START, EXPECTED_END, venue, "$3 Draft Beers", null);
            upcoming.setId(2L);

            when(venueRepository.findById(VENUE_ID)).thenReturn(Optional.of(venue));
            when(eventRepository.findByVenueIdOrderByStartTimeAsc(VENUE_ID))
                    .thenReturn(List.of(expired, upcoming));

            List<SpecialResponse> events = eventService.getEventsForVenue(VENUE_ID);

            assertThat(events).hasSize(2);
            assertThat(events.get(0).title()).isEqualTo("Yesterday's Happy Hour");
            assertThat(events.get(0).localStartTime()).isEqualTo("4:00 PM");
            assertThat(events.get(1).localStartTime()).isEqualTo("4:00 PM");
        }
    }
}
