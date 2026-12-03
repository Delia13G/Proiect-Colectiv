package com.proiect.pro;

import com.proiect.profile.User;
import java.time.Instant;
import java.util.List;

public record OpportunityDto(
    Long id,
    Long authorId,
    String authorName,
    String avatar,
    String title,
    String category,
    String description,
    String organization,
    String domain,
    boolean isActive,
    List<String> tags,
    boolean applied,
    Instant createdAt,
    Instant updatedAt
) {
    public static OpportunityDto from(ProOpportunity opp, String fallbackAvatar, boolean applied) {
        User author = opp.author;
        String resolvedAvatar = author.avatarUrl != null && !author.avatarUrl.isBlank()
            ? author.avatarUrl
            : fallbackAvatar;
        return new OpportunityDto(
            opp.id,
            author.id,
            author.displayName(),
            resolvedAvatar,
            opp.title,
            opp.category,
            opp.description,
            opp.organization,
            opp.domain,
            opp.isActive,
            opp.tags != null ? List.copyOf(opp.tags) : List.of(),
            applied,
            opp.createdAt,
            opp.updatedAt
        );
    }
}
