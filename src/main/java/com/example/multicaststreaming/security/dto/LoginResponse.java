package com.example.multicaststreaming.security.dto;

public record LoginResponse(
        String token,
        String role,
        String subject
) {
}

