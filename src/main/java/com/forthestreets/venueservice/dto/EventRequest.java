package com.forthestreets.venueservice.dto;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.forthestreets.venueservice.domain.HappyHour;
import com.forthestreets.venueservice.domain.Special;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;

import java.time.LocalDateTime;

/**
 * The write side of an event, discriminated by the same {@code type} values the
 * read side publishes.
 *
 * <p><b>Why the window is local wall-clock time.</b> Events persist as absolute
 * {@link java.time.Instant}s, but nobody schedules one that way. A manager says
 * "four to seven"; the venue's own {@code timeZone} is what turns that into a
 * moment on Earth. Accepting {@code Instant} here would push that conversion onto
 * every caller and get it wrong the week the clocks change.
 *
 * <p><b>Why sealed.</b> The service maps a request to an entity with an exhaustive
 * switch. Sealing turns "someone added a fourth event type and forgot the mapper"
 * from a runtime surprise into a compile error.
 */
@JsonTypeInfo(
        use = JsonTypeInfo.Id.NAME,
        include = JsonTypeInfo.As.PROPERTY,
        property = "type"
)
@JsonSubTypes({
        @JsonSubTypes.Type(value = HappyHourRequest.class, name = HappyHour.TYPE),
        @JsonSubTypes.Type(value = SpecialRequest.class,   name = Special.TYPE)
})
@Schema(
        description = "An event to attach to a venue. The 'type' property selects the shape.",
        discriminatorProperty = "type",
        subTypes = { HappyHourRequest.class, SpecialRequest.class }
)
public sealed interface EventRequest
        permits HappyHourRequest, SpecialRequest {

    String title();

    String description();

    /** Start of the window in the venue's own zone, e.g. {@code 2026-09-04T16:00:00}. */
    LocalDateTime localStartTime();

    /** End of the window in the venue's own zone. */
    LocalDateTime localEndTime();

    /**
     * Whether to publish the event. Absent means yes; only an explicit false
     * files it away without showing it to anyone.
     */
    Boolean active();

    /** Absent means published. */
    default boolean isActive() {
        return active() == null || active();
    }

    /**
     * Mirrors the {@code ck_events_window} check constraint at the API edge.
     *
     * <p>Bean Validation inherits constraints declared on an interface, and this
     * reads as the property {@code windowValid} because of the {@code is} prefix,
     * so it fires once here instead of being repeated on all three records. Without
     * it the database rejects the row and the caller sees a 500 rather than a 400.
     */
    @AssertTrue(message = "End time must be after start time")
    @Schema(hidden = true)
    default boolean isWindowValid() {
        return localStartTime() != null
                && localEndTime() != null
                && localEndTime().isAfter(localStartTime());
    }
}
