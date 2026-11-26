package com.cleanflow.repository;

import com.cleanflow.entity.*;
import org.springframework.data.jpa.repository.*;
/** JPA-доступ к категориям и проверка уникальности их названий. */
public interface CategoryRepository extends JpaRepository<Category, Long>, JpaSpecificationExecutor<Category> {
    /**
     * Ищет категорию с таким же названием без учёта регистра.
     * @param name название для проверки
     * @return {@code true}, если название уже используется
     */
    boolean existsByNameIgnoreCase(String name);
}
