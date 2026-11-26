package com.cleanflow.repository;

import com.cleanflow.entity.*;
import org.springframework.data.jpa.repository.*;
/** JPA-доступ к услугам с поддержкой фильтрации через спецификации. */
public interface CleaningServiceRepository extends JpaRepository<CleaningService, Long>, JpaSpecificationExecutor<CleaningService> {
    /**
     * Подсчитывает услуги категории независимо от их активности.
     * @param categoryId идентификатор категории
     * @return число связанных услуг
     */
    long countByCategoryId(Long categoryId);
}
