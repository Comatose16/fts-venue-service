package com.forthestreets.venueservice.service;

import com.forthestreets.venueservice.dto.EventRequest;
import com.forthestreets.venueservice.dto.SpecialResponse;

import java.util.List;

/**
 * The write side of a venue's schedule.
 *
 * <p>Deliberately not folded into {@link VenueService}: that interface is the
 * public discovery read path, and everything here is a privileged mutation. Two
 * interfaces means a security matcher can tell them apart later without the
 * consumers of either carrying methods they will never call.
 */
public interface EventService {

    /** Attaches a new event to a venue and returns it as the read path would render it. */
    SpecialResponse addEvent(Long venueId, EventRequest request);

    /** Every event on a venue's schedule, earliest first — past ones included. */
    List<SpecialResponse> getEventsForVenue(Long venueId);

    void deleteEvent(Long venueId, Long eventId);
}
