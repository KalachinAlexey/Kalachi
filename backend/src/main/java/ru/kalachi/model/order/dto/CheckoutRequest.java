package ru.kalachi.model.order.dto;

public record CheckoutRequest(Basket basket, Long expectedTotal) {}
