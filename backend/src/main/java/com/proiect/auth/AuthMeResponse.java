package com.proiect.auth;

import com.proiect.common.LensType;
import com.proiect.common.PresenceStatus;
import com.proiect.profile.User;
import java.time.Instant;

public record AuthMeResponse(
    Long id,
    String username,
    String firstName,
    String lastName,
    String displayName,
    String email,
    boolean emailVerified,
    String studentEmail,
    boolean isStudent,
    String university,
    String avatarUrl,
    PresenceStatus presenceStatus,
    LensType activeLens,
    Instant lastActiveAt
) {
    public static AuthMeResponse from(User user) {
        return new AuthMeResponse(
            user.id,
            user.username,
            user.firstName,
            user.lastName,
            user.displayName(),
            user.email,
            user.emailVerified,
            user.studentEmail,
            user.isVerifiedStudent(),
            user.university,
            user.avatarUrl,
            user.presenceStatus,
            user.activeLens,
            user.lastActiveAt
        );
    }
}