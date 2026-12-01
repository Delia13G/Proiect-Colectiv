package com.proiect.auth;

public record ResetPasswordRequest(String token, String newPassword) {
}
