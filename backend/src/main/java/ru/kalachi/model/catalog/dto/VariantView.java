package ru.kalachi.model.catalog.dto;

import java.util.UUID;

public record VariantView(UUID id, String size, long price, boolean available) {}
