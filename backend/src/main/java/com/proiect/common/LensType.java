package com.proiect.common;

import jakarta.ws.rs.BadRequestException;
import java.util.Locale;

public enum LensType {
    PRO,
    SOCIAL,
    DATE;

    public static LensType fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Lens type is required (PRO, SOCIAL, DATE).");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        try {
            return LensType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid lens type '" + raw + "'. Allowed values: PRO, SOCIAL, DATE.");
        }
    }
}
