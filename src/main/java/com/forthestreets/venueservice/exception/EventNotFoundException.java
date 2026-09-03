package com.forthestreets.venueservice.exception;

/**
 * Raised when an event id does not exist, or exists but belongs to a different
 * venue than the one in the path.
 *
 * <p>Both cases report the same 404 on purpose: answering "that event exists, but
 * not here" would let a caller enumerate other venues' event ids.
 */
public class EventNotFoundException extends VenueException {

    public EventNotFoundException(Long venueId, Long eventId) {
        super(String.format("Event with ID %d could not be found for venue %d.", eventId, venueId));
    }

    public EventNotFoundException(String message) {
        super(message);
    }
}
