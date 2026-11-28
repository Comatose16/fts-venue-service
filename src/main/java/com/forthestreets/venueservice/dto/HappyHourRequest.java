package com.forthestreets.venueservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/** A recurring-style drink and food window. Carries the two detail columns. */
public record HappyHourRequest(

        @NotBlank(message = "Title is required and cannot be blank")
        @Size(max = 255, message = "Title cannot exceed 255 characters")
        String title,

        String description,

        @NotNull(message = "Start time is required")
        LocalDateTime localStartTime,

        @NotNull(message = "End time is required")
        LocalDateTime localEndTime,

        String drinkSpecials,

        String foodSpecials,

        Boolean active

) implements EventRequest {}
