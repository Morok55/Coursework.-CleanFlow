package com.cleanflow.repository;

import com.cleanflow.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

/** JPA-доступ к заказам, блокировка при изменении и запросы для проверки связей. */
public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {
    /**
     * Получает номер из последовательности PostgreSQL. При откате транзакции возможны пропуски.
     * @return следующее значение для номера заказа
     */
    @Query(value = "select nextval('order_number_seq')", nativeQuery = true)
    long nextNumber();

    /**
     * Блокирует строку заказа до конца транзакции, чтобы изменения состава и статуса не выполнялись одновременно.
     * @param id идентификатор заказа
     * @return найденный заказ или пустое значение
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CleaningOrder o where o.id = :id")
    Optional<Order> findForUpdate(@Param("id") Long id);

    /**
     * Подсчитывает заказы клиента для его карточки.
     * @param clientId идентификатор клиента
     * @return число заказов
     */
    long countByClientId(Long clientId);
    /**
     * Проверяет, ссылаются ли заказы на удаляемую учётную запись.
     * @param clientId идентификатор в роли клиента
     * @param employeeId идентификатор в роли ответственного
     * @return {@code true}, если есть хотя бы одна ссылка
     */
    boolean existsByClientIdOrEmployeeId(Long clientId, Long employeeId);
    /**
     * Проверяет использование услуги в позициях заказов.
     * @param serviceId идентификатор услуги
     * @return {@code true}, если найдена позиция с этой услугой
     */
    boolean existsByItemsServiceId(Long serviceId);
    /**
     * Проверяет, участвовал ли пользователь в событиях истории заказов.
     * @param userId идентификатор пользователя
     * @return {@code true}, если пользователь указан в истории
     */
    boolean existsByHistoryChangedById(Long userId);
}
