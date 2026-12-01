package com.proiect.auth;

public record ChangePasswordRequest(String currentPassword, String newPassword) {
}
