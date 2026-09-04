package com.forthestreets.venueservice.mapper;

import com.forthestreets.venueservice.domain.Event;
import com.forthestreets.venueservice.domain.FlashDeal;
import com.forthestreets.venueservice.domain.HappyHour;
import com.forthestreets.venueservice.domain.Special;
import com.forthestreets.venueservice.domain.Venue;
import com.forthestreets.venueservice.dto.EventRequest;
import com.forthestreets.venueservice.dto.FlashDealRequest;
import com.forthestreets.venueservice.dto.HappyHourRequest;
import com.forthestreets.venueservice.dto.SpecialRequest;
import com.forthestreets.venueservice.dto.SpecialResponse;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Translation between event entities and their wire representations.
 *
 * <p>Lives here rather than on either service because both sides need it: the
 * discovery read path renders live events, and the write path renders back what
 * it just created.
 */
public final class EventMapper {

    /** "4:00 PM" — how the hours are printed on the venue's front door. */
    private static final DateTimeFormatter WALL_CLOCK =
            DateTimeFormatter.ofPattern("h:mm a", Locale.US);

    private EventMapper() {}

    /**
     * Builds the entity for a request, attached to nothing yet.
     *
     * <p>The switch is exhaustive over the sealed {@code EventRequest} hierarchy,
     * so there is deliberately no default arm: adding a fourth event type breaks
     * the build here instead of silently falling through at runtime.
     */
    public static Event toEntity(EventRequest request, Venue venue) {
        ZoneId zone = venue.getTimeZone();
        Instant start = toInstant(request.localStartTime(), zone);
        Instant end = toInstant(request.localEndTime(), zone);

        return switch (request) {
            case HappyHourRequest happyHour -> new HappyHour(
                    happyHour.title(), happyHour.description(), start, end, venue,
                    happyHour.drinkSpecials(), happyHour.foodSpecials());

            case FlashDealRequest flashDeal -> new FlashDeal(
                    flashDeal.title(), flashDeal.description(), start, end, venue,
                    flashDeal.isActive());

            case SpecialRequest special -> new Special(
                    special.title(), special.description(), start, end, venue,
                    special.conditions());
        };
    }

    public static SpecialResponse toResponse(Event event, ZoneId zone) {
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

    /**
     * Wall-clock time in the venue's zone to an absolute instant.
     *
     * <p>{@code atZone} resolves the two awkward days of the year for us: a local
     * time that does not exist (spring forward) is pushed past the gap, and an
     * ambiguous one (fall back) takes the earlier offset.
     */
    private static Instant toInstant(LocalDateTime localTime, ZoneId zone) {
        return localTime.atZone(zone).toInstant();
    }
}
