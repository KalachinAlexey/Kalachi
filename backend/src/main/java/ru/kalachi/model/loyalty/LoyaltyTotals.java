package ru.kalachi.model.loyalty;

import java.time.Instant;

public record LoyaltyTotals(long paid, Instant lastPurchase) {}
