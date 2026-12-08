package com.proiect.pro;

import java.util.List;

public record UpdateOpportunityRequest(
    String title,
    String category,
    String description,
    String organization,
    String domain,
    Boolean isActive,
    List<String> tags
) {
}
