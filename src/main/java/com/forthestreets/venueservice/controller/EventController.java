package com.forthestreets.venueservice.controller;

import com.forthestreets.venueservice.dto.EventRequest;
import com.forthestreets.venueservice.dto.SpecialResponse;
import com.forthestreets.venueservice.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * A venue's schedule: happy hours, flash deals and specials.
 *
 * <p>Nested under the venue because an event has no life of its own — the path
 * says what the JPA mapping says. Auth is deliberately not encoded in the URL:
 * when venue managers get to post their own events, that is a change to one
 * security matcher rather than to every client.
 */
@RestController
@RequestMapping("/api/v1/venues/{venueId}/events")
@Tag(name = "Events", description = "Create, list and remove the events attached to a venue.")
public class EventController {

    private static final Logger log = LoggerFactory.getLogger(EventController.class);

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping
    @Operation(summary = "Add an event to a venue",
            description = "Creates a happy hour, flash deal or special. The 'type' property "
                    + "selects the shape of the body. Times are wall-clock in the venue's own "
                    + "zone (e.g. 2026-09-04T16:00:00) and are stored as absolute instants.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Event created",
                    content = @Content(schema = @Schema(implementation = SpecialResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid payload, unknown type, or end time not after start time"),
            @ApiResponse(responseCode = "404", description = "Venue not found")
    })
    public ResponseEntity<SpecialResponse> addEvent(
            @PathVariable Long venueId,
            @Valid @RequestBody EventRequest request,
            UriComponentsBuilder uriBuilder) {

        log.info("Adding event '{}' to venue ID: {}", request.title(), venueId);

        SpecialResponse response = eventService.addEvent(venueId, request);

        URI location = uriBuilder
                .path("/api/v1/venues/{venueId}/events/{eventId}")
                .buildAndExpand(venueId, response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    @Operation(summary = "List a venue's events",
            description = "Every event on the venue's schedule, earliest first. Unlike /venues/live "
                    + "this does not filter on the time window — expired events are included so an "
                    + "operator can see and clean up what is there.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Events retrieved"),
            @ApiResponse(responseCode = "404", description = "Venue not found")
    })
    public ResponseEntity<List<SpecialResponse>> getEvents(@PathVariable Long venueId) {

        log.debug("Listing events for venue ID: {}", venueId);

        return ResponseEntity.ok(eventService.getEventsForVenue(venueId));
    }

    @DeleteMapping("/{eventId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove an event",
            description = "Permanently deletes the event. An event id that belongs to a different "
                    + "venue is reported as not found rather than deleted.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Event removed"),
            @ApiResponse(responseCode = "404", description = "Venue or event not found")
    })
    public void deleteEvent(@PathVariable Long venueId, @PathVariable Long eventId) {

        log.info("Removing event ID: {} from venue ID: {}", eventId, venueId);

        eventService.deleteEvent(venueId, eventId);
    }
}
