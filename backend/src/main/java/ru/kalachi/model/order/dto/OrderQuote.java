package ru.kalachi.model.order.dto;

import java.util.List;

public record OrderQuote(List<PurchaseItem> items, long subtotal, long discount, int points, long total,
                 int expectedPoints, long maxPoints) {}
