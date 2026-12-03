package com.proiect.pro;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ProProjectDto(
    Long id,
    Long ownerId,
    String ownerName,
    String title,
    String category,
    String description,
    String icon,
    int progress,
    LocalDate dueDate,
    boolean isNew,
    boolean dueSoon,
    Long conversationId,
    List<ProjectMemberDto> members,
    Instant createdAt,
    Instant updatedAt
) {
    public static ProProjectDto from(ProProject project, List<ProProjectMember> members) {
        boolean isNew = project.createdAt != null
            && Duration.between(project.createdAt, Instant.now()).toHours() < 48;
        boolean byDueDate = project.dueDate != null
            && !project.dueDate.isAfter(LocalDate.now().plusDays(7));
        boolean dueSoon = project.progress < 100 && (project.dueSoonOverride || byDueDate);

        List<ProjectMemberDto> memberDtos = members != null
            ? members.stream().map(ProjectMemberDto::from).toList()
            : List.of();

        return new ProProjectDto(
            project.id,
            project.owner.id,
            project.owner.displayName(),
            project.title,
            project.category,
            project.description,
            project.icon != null && !project.icon.isBlank() ? project.icon : "📁",
            project.progress,
            project.dueDate,
            isNew,
            dueSoon,
            project.conversationId,
            memberDtos,
            project.createdAt,
            project.updatedAt
        );
    }
}
