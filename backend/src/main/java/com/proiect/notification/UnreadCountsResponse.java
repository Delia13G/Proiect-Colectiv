package com.proiect.notification;

import com.fasterxml.jackson.annotation.JsonProperty;

public record UnreadCountsResponse(
    @JsonProperty("DATE") long date,
    @JsonProperty("SOCIAL") long social,
    @JsonProperty("PRO") long pro
) {
}
