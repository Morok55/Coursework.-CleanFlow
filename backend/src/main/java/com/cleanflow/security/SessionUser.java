package com.cleanflow.security;

import com.cleanflow.enums.Role;
import java.io.Serializable;
import java.security.Principal;
import org.springframework.lang.NonNull;

/**
 * Данные пользователя в серверной сессии. Пароль и его хеш в сессию не попадают.
 * @param id идентификатор учётной записи
 * @param role роль на момент записи контекста безопасности
 * @param version строковое значение времени обновления учётной записи
 */
public record SessionUser(@NonNull Long id, Role role, String version) implements Principal, Serializable {
    /**
     * Предоставляет стабильное имя пользователя для Spring Security.
     * @return строковое представление идентификатора
     */
    @Override
    public String getName() {
        return id.toString();
    }

    /**
     * Проверяет принадлежность к персоналу химчистки.
     * @return {@code true} для сотрудника и администратора
     */
    public boolean staff() {
        return role != Role.CLIENT;
    }
}
