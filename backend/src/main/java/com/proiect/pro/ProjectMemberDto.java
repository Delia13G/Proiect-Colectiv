package com.proiect.pro;

import com.proiect.profile.User;
import java.time.Instant;

public record ProjectMemberDto(
    Long id,
    Long userId,
    String username,
    String displayName,
    String avatarUrl,
    String role,
    Instant joinedAt
) {
    public static ProjectMemberDto from(ProProjectMember member) {
        User u = member.user;
        return new ProjectMemberDto(
            member.id,
            u.id,
            u.username,
            u.displayName(),
            u.avatarUrl,
            member.role,
            member.joinedAt
        );
    }
}
