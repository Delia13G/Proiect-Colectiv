package com.proiect.pro;

import jakarta.ws.rs.BadRequestException;
import java.util.Locale;

public enum OpportunityApplicationStatus {
    PENDING,
    SHORTLISTED,
    ACCEPTED,
    REJECTED;

    public static OpportunityApplicationStatus fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Application status is required (PENDING, SHORTLISTED, ACCEPTED, REJECTED).");
        }
        try {
            return OpportunityApplicationStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(
                "Invalid application status '" + raw + "'. Allowed: PENDING, SHORTLISTED, ACCEPTED, REJECTED."
            );
        }
    }
}
