package com.cleanflow.repository;

import com.cleanflow.entity.*;
import org.springframework.data.jpa.repository.*;
import com.cleanflow.enums.Role;
import java.util.Optional;

/** JPA-доступ к учётным записям и блокировка административных операций. */
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    /**
     * Ищет учётную запись по нормализованному email.
     * @param email адрес в нижнем регистре без пробелов по краям
     * @return учётная запись или пустое значение
     */
    Optional<User> findByEmail(String email);
    /**
     * Проверяет, занят ли нормализованный адрес.
     * @param email адрес в форме, используемой при хранении
     * @return {@code true}, если адрес уже используется
     */
    boolean existsByEmail(String email);
    /**
     * Считает учётные записи роли независимо от блокировки.
     * @param role роль для отчёта
     * @return число записей
     */
    long countByRole(Role role);

    /**
     * Берёт общую транзакционную блокировку PostgreSQL для проверки и изменения административного доступа.
     * @return служебное значение запроса
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(84206119)", nativeQuery = true)
    Integer lockAdministration();
}
