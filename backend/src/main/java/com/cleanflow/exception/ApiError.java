package com.cleanflow.exception;

import java.time.Instant;
import java.util.Map;

/**
 * Тело ответа REST API при ошибке.
 * @param code машинный код
 * @param message сообщение для пользователя
 * @param timestamp время формирования ответа
 * @param fieldErrors сообщения валидации по полям
 */
public record ApiError(String code, String message, Instant timestamp, Map<String, String> fieldErrors) {
    /**
     * Формирует ответ для ошибки, не привязанной к конкретным полям.
     * @param code машинный код
     * @param message сообщение для пользователя
     * @return ошибка с текущим временем и пустой картой ошибок полей
     */
    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Instant.now(), Map.of());
    }
}
