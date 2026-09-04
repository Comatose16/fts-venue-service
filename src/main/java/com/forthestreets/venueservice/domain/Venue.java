package com.forthestreets.venueservice.domain;

import jakarta.persistence.*;
import org.locationtech.jts.geom.Point;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "venues")
public class Venue {

    /** Every venue FTS knows about is in Los Angeles today. Explicit beats implicit. */
    public static final ZoneId DEFAULT_TIME_ZONE = ZoneId.of("America/Los_Angeles");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    private String address;

    @Column(nullable = false, columnDefinition = "GEOMETRY(Point, 4326)")
    private Point location;

    /**
     * The venue's local time zone, stored as an IANA id via {@code ZoneIdConverter}.
     *
     * <p>Specials are persisted as absolute instants. This is what turns one back
     * into the wall-clock time a customer standing outside the venue would read.
     */
    @Column(name = "time_zone", nullable = false, length = 64)
    private ZoneId timeZone = DEFAULT_TIME_ZONE;

    @OneToMany(mappedBy = "venue", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Event> events = new ArrayList<>();

    public Venue() {}

    public Venue(String name, String address, Point location) {
        this(name, address, location, DEFAULT_TIME_ZONE);
    }

    public Venue(String name, String address, Point location, ZoneId timeZone) {
        this.name = name;
        this.address = address;
        this.location = location;
        this.timeZone = timeZone == null ? DEFAULT_TIME_ZONE : timeZone;
    }

    public void addEvent(Event event) {
        this.events.add(event);
        event.setVenue(this);
    }

    public void removeEvent(Event event) {
        this.events.remove(event);
        event.setVenue(null);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public Point getLocation() { return location; }
    public void setLocation(Point location) { this.location = location; }

    public ZoneId getTimeZone() { return timeZone == null ? DEFAULT_TIME_ZONE : timeZone; }
    public void setTimeZone(ZoneId timeZone) { this.timeZone = timeZone == null ? DEFAULT_TIME_ZONE : timeZone; }

    public List<Event> getEvents() { return events; }
    public void setEvents(List<Event> events) { this.events = events; }
}
