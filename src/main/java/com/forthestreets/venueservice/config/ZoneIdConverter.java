package com.forthestreets.venueservice.config;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.ZoneId;

/**
 * Persists {@link ZoneId} as its IANA identifier ("America/Los_Angeles").
 *
 * <p>Applied automatically to every {@code ZoneId} attribute in the persistence
 * unit, so entities can hold a real time-zone type instead of a bare String.
 */
@Converter(autoApply = true)
public class ZoneIdConverter implements AttributeConverter<ZoneId, String> {

    @Override
    public String convertToDatabaseColumn(ZoneId zoneId) {
        return zoneId == null ? null : zoneId.getId();
    }

    @Override
    public ZoneId convertToEntityAttribute(String zoneId) {
        return zoneId == null || zoneId.isBlank() ? null : ZoneId.of(zoneId);
    }
}
