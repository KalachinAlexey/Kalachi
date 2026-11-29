package ru.kalachi.model.staff.dto;

import java.util.UUID;

public record WorkplaceView(UUID storeId, String address, String login, String role) {}
