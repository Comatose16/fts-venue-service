package com.forthestreets.venueservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

import java.time.Instant;

@Entity
@DiscriminatorValue(Special.TYPE)
public class Special extends Event {

    public static final String TYPE = "SPECIAL";

    @Column(name = "condition_details")
    private String conditionDetails;

    public Special() { super(); }

    public Special(String title, String description, Instant startTime, Instant endTime,
                   Venue venue, String conditionDetails) {
        super(title, description, startTime, endTime, venue);
        this.conditionDetails = conditionDetails;
    }

    @Override
    public String getEventType() { return TYPE; }

    public String getConditionDetails() { return conditionDetails; }
    public void setConditionDetails(String conditionDetails) { this.conditionDetails = conditionDetails; }
}
