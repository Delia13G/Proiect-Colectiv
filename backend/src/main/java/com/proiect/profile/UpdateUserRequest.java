package com.proiect.profile;

import java.time.LocalDate;

public record UpdateUserRequest(
    String username,
    String firstName,
    String lastName,
    String studentEmail,
    String phone,
    LocalDate birthDate,
    String avatarUrl,
    String university,
    String city,
    Double latitude,
    Double longitude
) {
}
