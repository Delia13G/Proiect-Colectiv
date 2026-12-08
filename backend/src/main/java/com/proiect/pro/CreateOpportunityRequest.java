package com.proiect.pro;

import java.util.List;

public record CreateOpportunityRequest(
    String title,
    String category,
    String description,
    String organization,
    String domain,
    List<String> tags
) {
}
