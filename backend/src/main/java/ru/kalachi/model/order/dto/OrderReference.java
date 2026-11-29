package ru.kalachi.model.order.dto;

import java.time.Instant;
import java.util.UUID;

public record OrderReference(UUID id, Instant createdAt) {}
