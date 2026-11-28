package com.forthestreets.venueservice.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "events")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "event_type", discriminatorType = DiscriminatorType.STRING)
public abstract class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    private String description;

    /**
     * Absolute start of the window, stored as TIMESTAMPTZ.
     *
     * <p>Deliberately {@link Instant} rather than {@code LocalDateTime}: a special
     * that runs "4pm to 7pm" is a fact about a specific moment on Earth, not about
     * whatever zone the database server was configured with. Render it in the
     * venue's own zone at the API edge.
     */
    @Column(name = "start_time", nullable = false)
    private Instant startTime;

    @Column(name = "end_time", nullable = false)
    private Instant endTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    /**
     * Whether this event is published.
     *
     * <p>The kill switch: an operator can pull an offer that is no longer being
     * honoured without deleting the row and losing the history. Discovery filters
     * on it; the admin listing deliberately does not, so a pulled event stays
     * visible to whoever has to manage it.
     */
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    // Standard Zero-Arg Constructor required by JPA
    protected Event() {}

    // Convenience Constructor
    public Event(String title, String description, Instant startTime, Instant endTime, Venue venue) {
        this.title = title;
        this.description = description;
        this.startTime = startTime;
        this.endTime = endTime;
        this.venue = venue;
    }

    /**
     * The discriminator value for this subtype, as stored in {@code events.event_type}.
     *
     * <p>Declared abstract rather than read reflectively from {@code @DiscriminatorValue},
     * so it stays correct when Hibernate hands back a proxy.
     */
    public abstract String getEventType();

    /**
     * True when this event's window contains the given instant, inclusive at both ends.
     *
     * <p>Named for the window, not for {@link #isActive()}: an event can be running
     * right now and still be unpublished, and the two questions must not blur.
     */
    public boolean isRunningAt(Instant moment) {
        return !startTime.isAfter(moment) && !endTime.isBefore(moment);
    }

    // Explicit Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Instant getStartTime() { return startTime; }
    public void setStartTime(Instant startTime) { this.startTime = startTime; }

    public Instant getEndTime() { return endTime; }
    public void setEndTime(Instant endTime) { this.endTime = endTime; }

    public Venue getVenue() { return venue; }
    public void setVenue(Venue venue) { this.venue = venue; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
