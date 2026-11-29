package ru.kalachi.model.loyalty.dto;

import ru.kalachi.model.loyalty.Tier;

import java.util.UUID;

public record LoyaltyCardView(String name, long balance, Tier tier, int percent, UUID favoriteId, String favorite,
                long rewardProgress, boolean rewardAvailable) {}
