package ru.kalachi.model.order.dto;

import ru.kalachi.model.order.OrderStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderView(UUID id, UUID storeId, UUID customerId, String customerName, OrderStatus status,
                 Instant createdAt, Instant closedAt, List<PurchaseItem> items, long total) {}
