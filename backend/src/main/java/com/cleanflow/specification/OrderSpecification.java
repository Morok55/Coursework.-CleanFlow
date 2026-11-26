package com.cleanflow.specification;

import com.cleanflow.entity.*;
import static com.cleanflow.specification.QuerySupport.*;
import java.util.ArrayList;
import java.util.Objects;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

/** Строит условия поиска заказов для JPA с учётом области доступа. */
public final class OrderSpecification {
    /** Оставляет построение условий статической операцией. */
    private OrderSpecification() {}

    /**
     * Объединяет активные фильтры через AND. В текстовом поиске использует EXISTS по позициям, чтобы совпадение в нескольких позициях не дублировало заказ.
     * @param query параметры поиска и фильтрации
     * @param clientId ограничение по клиенту или {@code null}
     * @param staff доступ к поиску по имени клиента и фильтру по ответственному
     * @return спецификация выборки
     * @throws com.cleanflow.exception.ApiException если диапазоны дат или стоимости недопустимы
     */
    public static Specification<Order> filter(OrdersQuery query, Long clientId, boolean staff) {
        prices(query.minPrice(), query.maxPrice());
        range(query.from(), query.to(), "дат оформления");
        range(query.dueFrom(), query.dueTo(), "дат готовности");
        return (root, dbQuery, cb) -> {
            var filters = new ArrayList<Predicate>();
            if (clientId != null) filters.add(cb.equal(root.get("client").get("id"), clientId));
            if (query.status() != null) filters.add(cb.equal(root.get("status"), query.status()));
            if (query.from() != null) filters.add(cb.greaterThanOrEqualTo(root.get("createdAt"), start(query.from())));
            if (query.to() != null) filters.add(cb.lessThan(root.get("createdAt"), start(query.to().plusDays(1))));
            if (query.minPrice() != null) filters.add(cb.ge(root.get("totalAmount"), query.minPrice()));
            if (query.maxPrice() != null) filters.add(cb.le(root.get("totalAmount"), query.maxPrice()));
            if (query.dueFrom() != null) filters.add(cb.greaterThanOrEqualTo(root.get("dueDate"), query.dueFrom()));
            if (query.dueTo() != null) filters.add(cb.lessThanOrEqualTo(root.get("dueDate"), query.dueTo()));
            if (staff && query.employeeId() != null) filters.add(cb.equal(root.get("employee").get("id"), query.employeeId()));

            if (!text(query.q()).isEmpty()) {
                var matchingItems = Objects.requireNonNull(dbQuery, "Для поиска по позициям нужен запрос выборки")
                        .subquery(Integer.class);
                var item = matchingItems.from(OrderItem.class);
                matchingItems.select(cb.literal(1)).where(cb.equal(item.get("order"), root),
                        contains(cb, item.get("serviceName"), query.q()));
                var search = cb.or(contains(cb, root.get("orderNumber"), query.q()), cb.exists(matchingItems));
                if (staff) search = cb.or(search, contains(cb, root.get("client").get("fullName"), query.q()));
                filters.add(search);
            }
            return cb.and(filters.toArray(Predicate[]::new));
        };
    }
}
