package ru.kalachi.model.order;

import ru.kalachi.model.catalog.CoffeeSize;

public record OrderItemDetails(OrderItem item, String name, CoffeeSize size, long catalogPrice) {}
