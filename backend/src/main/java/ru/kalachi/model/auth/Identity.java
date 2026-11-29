package ru.kalachi.model.auth;

import java.io.Serializable;
import java.util.UUID;

public record Identity(UUID id, UUID storeId, String role) implements Serializable {}
