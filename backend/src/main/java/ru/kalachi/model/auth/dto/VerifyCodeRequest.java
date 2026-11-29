package ru.kalachi.model.auth.dto;

public record VerifyCodeRequest(String phone, String code, String name) {}
