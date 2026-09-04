package com.forthestreets.venueservice.service;

import com.forthestreets.venueservice.domain.Event;
import com.forthestreets.venueservice.domain.Venue;
import com.forthestreets.venueservice.dto.EventRequest;
import com.forthestreets.venueservice.dto.SpecialResponse;
import com.forthestreets.venueservice.exception.EventNotFoundException;
import com.forthestreets.venueservice.exception.VenueNotFoundException;
import com.forthestreets.venueservice.mapper.EventMapper;
import com.forthestreets.venueservice.repository.EventRepository;
import com.forthestreets.venueservice.repository.VenueRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.util.List;

/**
 * Events belonging to a venue.
 *
 * <p><b>Why everything routes through the Venue.</b> {@code Event} is not an
 * aggregate root — it is mapped {@code cascade = ALL, orphanRemoval = true} and
 * has no independent existence. So writes go through {@link Venue#addEvent} and
 * {@link Venue#removeEvent} rather than {@code eventRepository.save/delete},
 * which keeps the back-reference and the collection in agreement and lets
 * orphan removal issue the delete.
 */
@Service
@Transactional(readOnly = true)
public class DefaultEventService implements EventService {

    private static final Logger log = LoggerFactory.getLogger(DefaultEventService.class);

    private final VenueRepository venueRepository;
    private final EventRepository eventRepository;

    public DefaultEventService(VenueRepository venueRepository, EventRepository eventRepository) {
        this.venueRepository = venueRepository;
        this.eventRepository = eventRepository;
    }

    @Override
    @Transactional
    public SpecialResponse addEvent(Long venueId, EventRequest request) {
        Venue venue = requireVenue(venueId);
        ZoneId zone = venue.getTimeZone();

        Event event = EventMapper.toEntity(request, venue);
        venue.addEvent(event);

        // The id is assigned on flush, and the response carries it. Without this the
        // caller gets a null id back and no Location header to follow.
        venueRepository.flush();

        log.info("Added {} '{}' to venue {} ({}), running {} to {} {}",
                event.getEventType(), event.getTitle(), venue.getName(), venueId,
                request.localStartTime(), request.localEndTime(), zone.getId());

        return EventMapper.toResponse(event, zone);
    }

    @Override
    public List<SpecialResponse> getEventsForVenue(Long venueId) {
        Venue venue = requireVenue(venueId);
        ZoneId zone = venue.getTimeZone();

        return eventRepository.findByVenueIdOrderByStartTimeAsc(venueId)
                .stream()
                .map(event -> EventMapper.toResponse(event, zone))
                .toList();
    }

    @Override
    @Transactional
    public void deleteEvent(Long venueId, Long eventId) {
        Venue venue = requireVenue(venueId);

        // Walking the aggregate is also the ownership check: an event id that belongs
        // to another venue is simply not in this collection, so it 404s rather than
        // deleting somebody else's row.
        Event event = venue.getEvents().stream()
                .filter(candidate -> candidate.getId().equals(eventId))
                .findFirst()
                .orElseThrow(() -> new EventNotFoundException(venueId, eventId));

        venue.removeEvent(event);

        log.info("Removed {} '{}' (ID {}) from venue {} ({})",
                event.getEventType(), event.getTitle(), eventId, venue.getName(), venueId);
    }

    private Venue requireVenue(Long venueId) {
        return venueRepository.findById(venueId)
                .orElseThrow(() -> new VenueNotFoundException(venueId));
    }
}
