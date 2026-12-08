package com.proiect.pro;

public record AddProjectMemberRequest(
    Long userId,
    String role
) {
}
