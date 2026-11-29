package ru.kalachi.model.auth.dto;

import java.time.Instant;

public record CodeResponse(String code, Instant expiresAt, boolean registrationRequired) {}
