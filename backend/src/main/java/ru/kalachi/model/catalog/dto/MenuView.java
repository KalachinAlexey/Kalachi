package ru.kalachi.model.catalog.dto;

import java.util.List;
import java.util.UUID;

public record MenuView(UUID id, String name, String description, String type, boolean available, List<VariantView> variants) {}
