package com.cleanflow.exception;

import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;

/** Бизнес-исключение с HTTP-статусом, кодом и сообщением для клиента. */
public class ApiException extends RuntimeException {
    /** Версия сериализованной формы исключения. */
    private static final long serialVersionUID = 1L;

    /** HTTP-статус для обработчика ошибок. */
    @NonNull
    public final HttpStatus status;
    /** Машинный код для клиента API. */
    public final String code;

    /**
     * Создаёт прикладную ошибку REST API.
     * @param status HTTP-статус ответа
     * @param code машинный код
     * @param message сообщение для пользователя
     */
    public ApiException(@NonNull HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /**
     * Формирует ошибку отсутствующей записи.
     * @param message сообщение для пользователя
     * @return ошибка со статусом 404
     */
    public static ApiException missing(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    /**
     * Формирует ошибку конфликта с текущим состоянием данных.
     * @param message сообщение для пользователя
     * @return ошибка со статусом 409
     */
    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    /**
     * Формирует ошибку недопустимого ввода.
     * @param message сообщение для пользователя
     * @return ошибка со статусом 400
     */
    public static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", message);
    }

    /**
     * Формирует ошибку недостаточных прав.
     * @param message сообщение для пользователя
     * @return ошибка со статусом 403
     */
    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}
