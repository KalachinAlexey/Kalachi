package ru.kalachi.model.order.dto;

import java.util.UUID;

public record BasketLine(UUID variantId, int quantity, Long unitPrice) {}
