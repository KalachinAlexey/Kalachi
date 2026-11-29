package ru.kalachi.model.loyalty.dto;

import ru.kalachi.model.loyalty.BonusReason;

import java.time.Instant;
import java.util.UUID;

public record BonusOperationView(Instant date, int points, BonusReason reason, UUID orderId) {}
