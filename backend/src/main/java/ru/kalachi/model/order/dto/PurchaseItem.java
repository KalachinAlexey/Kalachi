package ru.kalachi.model.order.dto;

import java.util.UUID;

public record PurchaseItem(UUID variantId, String name, String size, int quantity, long unitPrice, boolean reward) {}
