package com.cleanflow.entity;

import jakarta.persistence.*;
import com.cleanflow.enums.Role;

/** Учётная запись с контактами, ролью и состоянием доступа. Для HTTP-ответов используются отдельные DTO. */
@Entity
@Table(name = "users")
@org.hibernate.annotations.DynamicUpdate
public class User extends AuditedEntity {
    /** Создаёт учётную запись с доступом, включённым по умолчанию. */
    public User() {}
    /** Имя для профиля и карточек заказов. */
    public String fullName;
    /** Уникальный нормализованный адрес для входа. */
    public String email;
    /** Контактный телефон в виде, введённом пользователем. */
    public String phone;
    /** BCrypt-хеш пароля. Используется при аутентификации и проверке смены пароля. */
    public String passwordHash;
    /** Роль, используемая при проверке полномочий. */
    @Enumerated(EnumType.STRING)
    public Role role;
    /** Признак доступности входа и действующих сессий. */
    public boolean enabled = true;

    /**
     * Читает имя для представления участника заказа.
     * @return полное имя пользователя
     */
    public String getFullName() {
        return fullName;
    }
}
