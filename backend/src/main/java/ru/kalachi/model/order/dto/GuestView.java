package ru.kalachi.model.order.dto;

import ru.kalachi.model.loyalty.Tier;

import java.util.UUID;

public record GuestView(UUID id, String name, String phone, long balance, Tier tier, UUID favoriteId, boolean rewardAvailable) {}
