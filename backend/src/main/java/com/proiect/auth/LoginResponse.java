package com.proiect.auth;

public record LoginResponse(
    String token,
    boolean isStudent,
    Long userId,
    String username,
    long expiresInSeconds
) {
}
