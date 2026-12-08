package com.proiect.pro;

import java.time.Instant;

public record ProConnectionDto(
    Long id,
    Long requesterId,
    String requesterName,
    String requesterRole,
    String requesterAvatar,
    Long targetUserId,
    Long targetProfileId,
    String targetName,
    String targetRole,
    String targetAvatar,
    String pitchMessage,
    ProConnectionStatus status,
    Long conversationId,
    Instant createdAt,
    Instant respondedAt
) {
}
