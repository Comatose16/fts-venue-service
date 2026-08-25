package com.forthestreets.venueservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

import java.time.Instant;

@Entity
@DiscriminatorValue(FlashDeal.TYPE)
public class FlashDeal extends Event {

    public static final String TYPE = "FLASH_DEAL";

    @Column(name = "is_active")
    private boolean isActive = true;

    public FlashDeal() { super(); }

    public FlashDeal(String title, String description, Instant startTime, Instant endTime,
                     Venue venue, boolean isActive) {
        super(title, description, startTime, endTime, venue);
        this.isActive = isActive;
    }

    @Override
    public String getEventType() { return TYPE; }

    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { this.isActive = active; }
}
