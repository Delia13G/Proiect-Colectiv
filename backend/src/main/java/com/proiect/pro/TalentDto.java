package com.proiect.pro;

import java.util.List;

public record TalentDto(
    Long id,
    Long userId,
    String name,
    Integer age,
    String role,
    boolean verified,
    String avatar,
    List<String> skills,
    String bio,
    String domain,
    String university,
    String city,
    boolean availableForInternship,
    Double distanceKm,
    boolean connected,
    String connectionStatus
) {
}
