package com.forthestreets.venueservice.service;

import com.forthestreets.venueservice.dto.LiveVenueResponse;
import com.forthestreets.venueservice.dto.NearbyVenueResponse;
import com.forthestreets.venueservice.dto.VenueRequest;
import com.forthestreets.venueservice.dto.VenueResponse;

import java.util.List;

public interface VenueService {

    VenueResponse createVenue(VenueRequest request);

    VenueResponse getVenueById(Long id);

    /** Venues inside the radius, nearest first. */
    List<NearbyVenueResponse> getVenuesNearby(double latitude, double longitude,
                                              double radiusInMeters, int limit, int offset);

    /** Venues inside the radius that have a special running right now, nearest first. */
    List<LiveVenueResponse> getLiveVenuesNearby(double latitude, double longitude,
                                                double radiusInMeters, int limit, int offset);

    VenueResponse updateVenue(Long id, VenueRequest request);

    void deleteVenue(Long id);
}
