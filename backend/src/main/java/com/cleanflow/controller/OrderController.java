package com.cleanflow.controller;

import com.cleanflow.dto.OrderDto.*;
import com.cleanflow.dto.PageResult;
import com.cleanflow.security.SessionUser;
import com.cleanflow.service.OrderService;
import com.cleanflow.specification.QuerySupport.OrdersQuery;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** REST API для списка, карточки и жизненного цикла заказов. Проверка владельца и допустимых действий выполняется в сервисе. */
@RestController
@RequestMapping("/api/orders")
public class OrderController {
    /** Ведёт заказы и проверяет доступ к ним. */
    private final OrderService orders;

    /**
     * Подключает операции с заказами к REST API.
     * @param orders сервис заказов
     */
    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    /**
     * Возвращает заказы, доступные текущему пользователю.
     * @param user пользователь сессии
     * @param query фильтры, сортировка и параметры страницы
     * @return страница заказов
     */
    @GetMapping
    public PageResult<Entry> list(@AuthenticationPrincipal SessionUser user, @ModelAttribute OrdersQuery query) {
        return orders.search(user, query, null);
    }

    /**
     * Читает карточку заказа для просмотра или редактирования.
     * @param user пользователь сессии
     * @param id идентификатор заказа
     * @return карточка заказа
     */
    @GetMapping("/{id}")
    public Detail detail(@AuthenticationPrincipal SessionUser user, @PathVariable Long id) { return orders.detail(user, id); }

    /**
     * Оформляет заявку от текущего клиента или от имени клиента, выбранного персоналом.
     * @param user пользователь сессии
     * @param input состав заявки и данные оформления
     * @return новая заявка
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Detail create(@AuthenticationPrincipal SessionUser user, @Valid @RequestBody Write input) {
        return orders.create(user, input);
    }

    /**
     * Принимает полный состав заказа для редактирования персоналом.
     * @param user сотрудник или администратор
     * @param id идентификатор заказа
     * @param input новый состав, комментарий и срок
     * @return обновлённая карточка
     */
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    @PutMapping("/{id}")
    public Detail update(@AuthenticationPrincipal SessionUser user, @PathVariable Long id, @Valid @RequestBody Write input) {
        return orders.update(user, id, input);
    }

    /**
     * Передаёт удаление заявки в сервис для проверки статуса.
     * @param user администратор
     * @param id идентификатор заявки
     */
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal SessionUser user, @PathVariable Long id) { orders.delete(user, id); }

    /**
     * Запрашивает переход статуса с учётом роли и текущего состояния заказа.
     * @param user пользователь сессии
     * @param id идентификатор заказа
     * @param input новый статус и параметры перехода
     * @return карточка после перехода
     */
    @PatchMapping("/{id}/status")
    public Detail transition(@AuthenticationPrincipal SessionUser user, @PathVariable Long id,
                             @Valid @RequestBody StatusChange input) {
        return orders.changeStatus(user, id, input);
    }

    /**
     * Возвращает историю доступного пользователю заказа.
     * @param user пользователь сессии
     * @param id идентификатор заказа
     * @return события в хронологическом порядке
     */
    @GetMapping("/{id}/history")
    public List<History> history(@AuthenticationPrincipal SessionUser user, @PathVariable Long id) { return orders.history(user, id); }
}
