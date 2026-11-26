package com.cleanflow.dto;

import com.cleanflow.enums.Role;
import jakarta.validation.constraints.*;
import java.time.Instant;

/** Контракты REST API для регистрации, входа, профиля и управления доступом. */
public final class AccountDto {
    /** Объединяет контракты учётных записей без создания экземпляра. */
    private AccountDto() {}

    /** Ограничивает строку телефона цифрами, пробелами и допустимыми знаками. */
    public static final String PHONE = "^\\+?[0-9 ()-]{7,24}$";
    /** Сообщение при пустом или слишком длинном ФИО. */
    public static final String NAME_ERROR = "Укажите ФИО длиной до 120 символов";
    /** Сообщение при неверном или отсутствующем адресе. */
    public static final String EMAIL_ERROR = "Укажите действительный email";
    /** Сообщение при неверном формате номера. */
    public static final String PHONE_ERROR = "Укажите корректный телефон";
    /** Сообщение о допустимой длине поля пароля. */
    public static final String PASSWORD_ERROR = "Используйте от 8 до 72 символов";

    /**
     * Данные для регистрации клиента. Строковое представление скрывает пароль.
     * @param fullName полное имя
     * @param email адрес для входа
     * @param phone контактный телефон
     * @param password пароль до хеширования
     */
    public record Registration(
            @NotBlank(message = NAME_ERROR) @Size(max = 120, message = NAME_ERROR) String fullName,
            @NotBlank(message = EMAIL_ERROR) @Email(message = EMAIL_ERROR) @Size(max = 254, message = EMAIL_ERROR) String email,
            @NotBlank(message = PHONE_ERROR) @Pattern(regexp = PHONE, message = PHONE_ERROR) String phone,
            @NotBlank(message = PASSWORD_ERROR) @Size(min = 8, max = 72, message = PASSWORD_ERROR) String password) {
        /** @return представление регистрации со скрытым паролем */
        @Override public String toString() { return "Registration[password=PROTECTED]"; }
    }

    /**
     * Контактные данные, которые пользователь может изменить сам.
     * @param fullName полное имя
     * @param email адрес для входа
     * @param phone контактный телефон
     */
    public record Profile(
            @NotBlank(message = NAME_ERROR) @Size(max = 120, message = NAME_ERROR) String fullName,
            @NotBlank(message = EMAIL_ERROR) @Email(message = EMAIL_ERROR) @Size(max = 254, message = EMAIL_ERROR) String email,
            @NotBlank(message = PHONE_ERROR) @Pattern(regexp = PHONE, message = PHONE_ERROR) String phone) {}

    /**
     * Данные для входа. Строковое представление скрывает пароль.
     * @param email адрес учётной записи
     * @param password пароль для проверки
     */
    public record Login(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {
        /** @return представление запроса на вход со скрытым паролем */
        @Override public String toString() { return "Login[password=PROTECTED]"; }
    }
    /**
     * Данные для смены пароля. Строковое представление скрывает оба пароля.
     * @param currentPassword текущий пароль для проверки
     * @param newPassword новый пароль до хеширования
     */
    public record PasswordChange(@NotBlank @Size(max = 72) String currentPassword,
            @NotBlank(message = PASSWORD_ERROR) @Size(min = 8, max = 72, message = PASSWORD_ERROR) String newPassword) {
        /** @return представление запроса на смену пароля со скрытыми значениями */
        @Override public String toString() { return "PasswordChange[passwords=PROTECTED]"; }
    }
    /**
     * Запрос на назначение другой роли.
     * @param role роль после изменения
     */
    public record RoleChange(@NotNull Role role) {}
    /**
     * Запрос на изменение активности учётной записи.
     * @param enabled {@code true} для разблокировки, {@code false} для блокировки
     */
    public record EnabledChange(@NotNull Boolean enabled) {}
    /**
     * Профиль для HTTP-ответа без полей аутентификации.
     * @param id идентификатор учётной записи
     * @param fullName полное имя
     * @param email адрес для входа
     * @param phone контактный телефон
     * @param role текущая роль
     * @param enabled признак активной учётной записи
     * @param createdAt время регистрации
     */
    public record Account(Long id, String fullName, String email, String phone, Role role,
                          boolean enabled, Instant createdAt) {}
    /**
     * Карточка клиента для персонала.
     * @param account профиль клиента
     * @param orderCount число его заказов
     */
    public record Client(Account account, long orderCount) {}
}
