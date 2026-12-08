package com.proiect.common;

import jakarta.ws.rs.BadRequestException;
import java.util.Locale;

public enum PresenceStatus {
    ONLINE,
    AWAY,
    BUSY,
    DND,
    OFFLINE;

    public static PresenceStatus fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Presence status is required (ONLINE, AWAY, BUSY, DND, OFFLINE).");
        }
        try {
            return PresenceStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(
                "Invalid presence status '" + raw + "'. Allowed values: ONLINE, AWAY, BUSY, DND, OFFLINE."
            );
        }
    }
}
