package ru.kalachi.model.order.dto;

import java.util.List;
import java.util.UUID;

public record Basket(List<BasketLine> lines, int points, UUID customerId, UUID favoriteId, UUID rewardVariantId) {}
