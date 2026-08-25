package com.forthestreets.venueservice.service;

import com.forthestreets.venueservice.domain.Event;
import com.forthestreets.venueservice.domain.HappyHour;
import com.forthestreets.venueservice.domain.Special;
import com.forthestreets.venueservice.domain.Venue;
import com.forthestreets.venueservice.dto.LiveVenueResponse;
import com.forthestreets.venueservice.dto.NearbyVenueResponse;
import com.forthestreets.venueservice.dto.SpecialResponse;
import com.forthestreets.venueservice.dto.VenueRequest;
import com.forthestreets.venueservice.dto.VenueResponse;
import com.forthestreets.venueservice.exception.VenueNotFoundException;
import com.forthestreets.venueservice.repository.EventRepository;
import com.forthestreets.venueservice.repository.NearbyVenueProjection;
import com.forthestreets.venueservice.repository.VenueRepository;
import com.forthestreets.venueservice.util.GeometryUtils;
import org.locationtech.jts.geom.Point;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class BarService implements VenueService {

    private static final Logger log = LoggerFactory.getLogger(BarService.class);

    /** "4:00 PM" — how the hours are printed on the bar's front door. */
    private static final DateTimeFormatter WALL_CLOCK =
            DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private final VenueRepository venueRepository;
    private final EventRepository eventRepository;
    private final Clock clock;

    public BarService(VenueRepository venueRepository, EventRepository eventRepository, Clock clock) {
        this.venueRepository = venueRepository;
        this.eventRepository = eventRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public VenueResponse createVenue(VenueRequest request) {
        Point spatialPoint = GeometryUtils.createPoint(request.latitude(), request.longitude());
        Venue venue = new Venue(request.name(), request.address(), spatialPoint);

        Venue savedVenue = venueRepository.save(venue);

        return mapToResponse(savedVenue);
    }

    @Override
    public VenueResponse getVenueById(Long id) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new VenueNotFoundException(id));
        return mapToResponse(venue);
    }

    @Override
    public List<NearbyVenueResponse> getVenuesNearby(double latitude, double longitude,
                                                     double radiusInMeters, int limit, int offset) {
        return venueRepository
                .findVenuesNearby(latitude, longitude, radiusInMeters, limit, offset)
                .stream()
                .map(BarService::mapToNearbyResponse)
                .toList();
    }

    @Override
    public List<LiveVenueResponse> getLiveVenuesNearby(double latitude, double longitude,
                                                       double radiusInMeters, int limit, int offset) {
        Instant now = clock.instant();

        List<NearbyVenueProjection> venues = venueRepository.findVenuesNearbyWithLiveSpecials(
                latitude, longitude, radiusInMeters, now, limit, offset);

        if (venues.isEmpty()) {
            log.debug("No venues with live specials within {}m of ({}, {})", radiusInMeters, latitude, longitude);
            return List.of();
        }

        // Second and final query: every live special for the venues we just found,
        // fetched in one statement and grouped in memory. Two round trips total,
        // regardless of how many venues came back.
        List<Long> venueIds = venues.stream().map(NearbyVenueProjection::getId).toList();
        Map<Long, List<Event>> specialsByVenue = eventRepository
                .findActiveEventsForVenues(venueIds, now)
                .stream()
                .collect(Collectors.groupingBy(event -> event.getVenue().getId()));

        return venues.stream()
                .map(venue -> mapToLiveResponse(venue, specialsByVenue.getOrDefault(venue.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional
    public VenueResponse updateVenue(Long id, VenueRequest request) {
        Venue venue = venueRepository.findById(id)
                .orElseThrow(() -> new VenueNotFoundException(id));

        Point spatialPoint = GeometryUtils.createPoint(request.latitude(), request.longitude());

        venue.setName(request.name());
        venue.setAddress(request.address());
        venue.setLocation(spatialPoint);

        // No explicit repository.save() needed here because of @Transactional state management!
        return mapToResponse(venue);
    }

    @Override
    @Transactional
    public void deleteVenue(Long id) {
        if (!venueRepository.existsById(id)) {
            throw new VenueNotFoundException(id);
        }

        venueRepository.deleteById(id);
    }

    private static VenueResponse mapToResponse(Venue venue) {
        return new VenueResponse(
                venue.getId(),
                venue.getName(),
                venue.getAddress(),
                venue.getLocation().getY(),
                venue.getLocation().getX(),
                venue.getTimeZone().getId()
        );
    }

    private static NearbyVenueResponse mapToNearbyResponse(NearbyVenueProjection venue) {
        double meters = distanceMeters(venue);
        return new NearbyVenueResponse(
                venue.getId(),
                venue.getName(),
                venue.getAddress(),
                venue.getLatitude(),
                venue.getLongitude(),
                zoneOf(venue).getId(),
                round(meters),
                round(GeometryUtils.metersToMiles(meters))
        );
    }

    private static LiveVenueResponse mapToLiveResponse(NearbyVenueProjection venue, List<Event> specials) {
        ZoneId zone = zoneOf(venue);
        double meters = distanceMeters(venue);

        return new LiveVenueResponse(
                venue.getId(),
                venue.getName(),
                venue.getAddress(),
                venue.getLatitude(),
                venue.getLongitude(),
                zone.getId(),
                round(meters),
                round(GeometryUtils.metersToMiles(meters)),
                specials.stream().map(special -> mapToSpecialResponse(special, zone)).toList()
        );
    }

    private static SpecialResponse mapToSpecialResponse(Event event, ZoneId zone) {
        String drinkSpecials = null;
        String foodSpecials = null;
        String conditions = null;

        switch (event) {
            case HappyHour happyHour -> {
                drinkSpecials = happyHour.getDrinkSpecialsDetail();
                foodSpecials = happyHour.getFoodSpecialsDetail();
            }
            case Special special -> conditions = special.getConditionDetails();
            default -> { /* FlashDeal carries no extra copy of its own */ }
        }

        return new SpecialResponse(
                event.getId(),
                event.getEventType(),
                event.getTitle(),
                event.getDescription(),
                event.getStartTime(),
                event.getEndTime(),
                WALL_CLOCK.format(event.getStartTime().atZone(zone)),
                WALL_CLOCK.format(event.getEndTime().atZone(zone)),
                drinkSpecials,
                foodSpecials,
                conditions
        );
    }

    private static ZoneId zoneOf(NearbyVenueProjection venue) {
        String zone = venue.getTimeZone();
        return zone == null || zone.isBlank() ? Venue.DEFAULT_TIME_ZONE : ZoneId.of(zone);
    }

    private static double distanceMeters(NearbyVenueProjection venue) {
        return venue.getDistanceMeters() == null ? 0d : venue.getDistanceMeters();
    }

    /** One decimal place is all the precision a "0.4 mi away" label can use. */
    private static double round(double value) {
        return Math.round(value * 10d) / 10d;
    }
}
