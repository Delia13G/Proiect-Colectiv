package com.proiect.profile;

import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;
import java.time.Instant;
import java.time.LocalDate;

public record UserDto(
    Long id,
    String username,
    String firstName,
    String lastName,
    String displayName,
    String email,
    boolean emailVerified,
    String studentEmail,
    boolean isStudent,
    String phone,
    LocalDate birthDate,
    Integer age,
    String avatarUrl,
    String university,
    String city,
    Double latitude,
    Double longitude,
    PresenceStatus presenceStatus,
    LensType activeLens,
    Instant lastActiveAt,
    Instant createdAt
) {
    public static UserDto from(User user) {
        return new UserDto(
            user.id,
            user.username,
            user.firstName,
            user.lastName,
            user.displayName(),
            user.email,
            user.emailVerified,
            user.studentEmail,
            user.isVerifiedStudent(),
            user.phone,
            user.birthDate,
            user.computeAge(),
            user.avatarUrl,
            user.university,
            user.city,
            user.latitude,
            user.longitude,
            user.presenceStatus,
            user.activeLens,
            user.lastActiveAt,
            user.createdAt
        );
    }
}