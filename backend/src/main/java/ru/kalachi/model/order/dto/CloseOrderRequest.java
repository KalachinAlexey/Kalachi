package ru.kalachi.model.order.dto;

import ru.kalachi.model.order.OrderStatus;

public record CloseOrderRequest(OrderStatus status) {}
