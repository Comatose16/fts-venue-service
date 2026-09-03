package com.forthestreets.venueservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * A short-notice deal.
 *
 * <p>{@code active} is the kill switch: it lets a venue pull a deal before its
 * window closes without deleting the record. Defaults to true when omitted.
 */
public record FlashDealRequest(

        @NotBlank(message = "Title is required and cannot be blank")
        @Size(max = 255, message = "Title cannot exceed 255 characters")
        String title,

        String description,

        @NotNull(message = "Start time is required")
        LocalDateTime localStartTime,

        @NotNull(message = "End time is required")
        LocalDateTime localEndTime,

        Boolean active

) implements EventRequest {

    /** Absent means live. Only an explicit false pulls the deal. */
    public boolean isActive() {
        return active == null || active;
    }
}
