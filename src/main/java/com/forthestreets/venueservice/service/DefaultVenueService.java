package com.forthestreets.venueservice.service;

import com.forthestreets.venueservice.domain.Event;
import com.forthestreets.venueservice.domain.FlashDeal;
import com.forthestreets.venueservice.domain.Venue;
import com.forthestreets.venueservice.dto.LiveVenueResponse;
import com.forthestreets.venueservice.dto.NearbyVenueResponse;
import com.forthestreets.venueservice.dto.SpecialResponse;
import com.forthestreets.venueservice.dto.VenueRequest;
import com.forthestreets.venueservice.dto.VenueResponse;
import com.forthestreets.venueservice.exception.VenueNotFoundException;
import com.forthestreets.venueservice.mapper.EventMapper;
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
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class DefaultVenueService implements VenueService {

    private static final Logger log = LoggerFactory.getLogger(DefaultVenueService.class);

    private final VenueRepository venueRepository;
    private final EventRepository eventRepository;
    private final Clock clock;

    public DefaultVenueService(VenueRepository venueRepository, EventRepository eventRepository, Clock clock) {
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
                .map(DefaultVenueService::mapToNearbyResponse)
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
                .filter(DefaultVenueService::isPubliclyVisible)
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
                specials.stream().map(special -> EventMapper.toResponse(special, zone)).toList()
        );
    }

    /**
     * A flash deal can be pulled before its window closes, and {@code is_active} is
     * that switch. No other event type carries one, so nothing else is filtered here.
     *
     * <p>The SQL sweep applies the same rule so a venue whose only live event is a
     * pulled deal never reaches this method; this second check is what stops that
     * deal appearing among a venue's specials when it has other events running.
     */
    private static boolean isPubliclyVisible(Event event) {
        return !(event instanceof FlashDeal deal) || deal.isActive();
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
