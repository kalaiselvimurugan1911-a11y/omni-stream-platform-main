package com.example.multicaststreaming.content.dto;

import jakarta.validation.constraints.NotBlank;

public record ContentCreateRequest(
        @NotBlank String title,
        @NotBlank String filepath
) {
}

