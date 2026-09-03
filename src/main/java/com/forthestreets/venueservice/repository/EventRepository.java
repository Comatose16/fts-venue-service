package com.forthestreets.venueservice.repository;

import com.forthestreets.venueservice.domain.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Repository
public interface EventRepository extends JpaRepository<Event, Long> {

    /**
     * Every event running at {@code now}, across all venues.
     *
     * <p>The instant is a bound parameter rather than the database's
     * {@code CURRENT_TIMESTAMP}: the answer should not depend on which zone the
     * database server happens to be configured with, and tests need to be able
     * to pin it.
     */
    @Query("""
            SELECT e FROM Event e
            WHERE e.startTime <= :now
              AND e.endTime   >= :now
            ORDER BY e.startTime
            """)
    List<Event> findAllActiveEventsAt(@Param("now") Instant now);

    /**
     * Events running at {@code now} for a known set of venues.
     *
     * <p>{@code JOIN FETCH} pulls each event's venue in the same statement, which
     * is what keeps the /live endpoint at two queries total instead of one per
     * venue in the result set.
     */
    @Query("""
            SELECT e FROM Event e
            JOIN FETCH e.venue v
            WHERE v.id IN :venueIds
              AND e.startTime <= :now
              AND e.endTime   >= :now
            ORDER BY e.startTime
            """)
    List<Event> findActiveEventsForVenues(@Param("venueIds") Collection<Long> venueIds,
                                          @Param("now") Instant now);

    /**
     * A venue's whole schedule, earliest first.
     *
     * <p>Unlike the live sweep this applies no time filter: an operator managing a
     * venue needs to see expired events in order to clean them up.
     */
    List<Event> findByVenueIdOrderByStartTimeAsc(Long venueId);
}
