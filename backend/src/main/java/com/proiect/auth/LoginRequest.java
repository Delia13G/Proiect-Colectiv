package com.proiect.auth;

public record LoginRequest(
    String email,
    String password,
    Boolean rememberMe
) {
    public LoginRequest(String email, String password) {
        this(email, password, false);
    }
}
