package com.cleanflow.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Преобразует исключения в единый формат REST API. Клиент получает прикладное сообщение, а детали внутренних ошибок остаются на сервере. */
@RestControllerAdvice
public class GlobalExceptionHandler {
    /** Создаёт обработчик исключений для регистрации в Spring MVC. */
    public GlobalExceptionHandler() {}
    /**
     * Передаёт статус и сообщение бизнес-ошибки.
     * @param error исключение сервиса
     * @return ответ с прикладным кодом ошибки
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> business(ApiException error) {
        return ResponseEntity.status(error.status).body(ApiError.of(error.code, error.getMessage()));
    }

    /**
     * Группирует сообщения валидации по полям, сохраняя первое сообщение для каждого поля.
     * @param error результат проверки тела запроса
     * @return ответ 400 с ошибками полей
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> validation(MethodArgumentNotValidException error) {
        var fields = new LinkedHashMap<String, String>();
        error.getBindingResult().getFieldErrors().forEach(field -> {
            String message = field.getDefaultMessage();
            String description = switch (field.getCode()) {
                case "NotNull", "NotBlank", "NotEmpty" -> "Заполните обязательное поле";
                case "Min", "Max", "DecimalMin", "Positive", "Digits" -> "Число вне допустимого диапазона";
                case "Size" -> message != null && message.matches(".*[А-Яа-яЁё].*")
                        ? message : "Недопустимая длина";
                case null, default -> message != null ? message : "Некорректное значение";
            };
            fields.putIfAbsent(field.getField(), description);
        });
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION", "Проверьте заполнение полей", Instant.now(), fields));
    }

    /**
     * Обрабатывает запросы с недопустимым форматом тела или параметров.
     * @param error ошибка чтения тела или привязки параметров
     * @return ответ 400 с общим сообщением
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            org.springframework.validation.BindException.class})
    public ResponseEntity<ApiError> malformed(Exception error) {
        return business(ApiException.invalid("Проверьте формат и значения параметров запроса"));
    }

    /**
     * Переводит нарушение ограничения целостности в конфликт.
     * @return ответ 409 без деталей SQL
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> integrity() {
        return business(ApiException.conflict("Запись уже существует или используется в связанных данных"));
    }

    /**
     * Сообщает об отказе в доступе.
     * @return ответ 403
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> forbidden() {
        return business(ApiException.forbidden("У вас нет доступа к этой операции"));
    }

    /**
     * Обрабатывает отсутствие запрошенного ресурса.
     * @return ответ 404
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> notFound() {
        return business(ApiException.missing("Запрашиваемый адрес не найден"));
    }

    /**
     * Сообщает о недоступности базы данных.
     * @return ответ 503
     */
    @ExceptionHandler({DataAccessResourceFailureException.class, org.springframework.transaction.CannotCreateTransactionException.class})
    public ResponseEntity<ApiError> database() {
        return ResponseEntity.status(503).body(ApiError.of("DATABASE_UNAVAILABLE", "База данных временно недоступна. Повторите запрос позже"));
    }

    /**
     * Журналирует тип неожиданного исключения и возвращает общее сообщение.
     * @param error необработанное исключение
     * @return ответ 500 без внутренних деталей
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception error) {
        LoggerFactory.getLogger(getClass()).error("Неожиданная ошибка API: {}", error.getClass().getSimpleName());
        return ResponseEntity.internalServerError().body(ApiError.of("INTERNAL_ERROR", "Операцию не удалось выполнить. Повторите запрос позже"));
    }
}
