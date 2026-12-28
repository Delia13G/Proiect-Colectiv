package com.proiect.profile;

import java.time.Instant;

public record BlockedUserDto(
    Long userId,
    String username,
    String displayName,
    String avatarUrl,
    Instant blockedAt
) {
    public static BlockedUserDto from(User user, Instant blockedAt) {
        return new BlockedUserDto(
            user.id,
            user.username,
            user.displayName(),
            user.avatarUrl,
            blockedAt
        );
    }
}
