package ru.kalachi.model.customer.dto;

import ru.kalachi.model.loyalty.Tier;

import java.util.UUID;

public record CustomerAdminView(UUID id, String name, String phone, boolean active, Tier tier) {}
