package ru.kalachi.service;

import ru.kalachi.model.error.ApiException;

final class InputValidation {
    private InputValidation() {}

    static String phone(String value) {
        if (value == null || !value.matches("[+0-9 ()-]+")) {
            throw ApiException.invalid("Введите российский номер телефона");
        }
        String digits = value.replaceAll("[^0-9]", "");
        if (digits.length() == 10) {
            digits = "7" + digits;
        }
        if (digits.length() != 11 || !(digits.startsWith("7") || digits.startsWith("8"))) {
            throw ApiException.invalid("Введите российский номер телефона");
        }
        return "+7" + digits.substring(1);
    }

    static String label(String value, String message) {
        if (value == null || value.isBlank()) {
            throw ApiException.invalid(message);
        }
        return value.strip();
    }
}
