package com.cleanflow.controller;

import com.cleanflow.dto.AccountDto.*;
import com.cleanflow.dto.OrderDto.Entry;
import com.cleanflow.dto.OrderDto.Person;
import com.cleanflow.dto.PageResult;
import com.cleanflow.security.SessionUser;
import com.cleanflow.service.*;
import com.cleanflow.specification.QuerySupport.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Ограничивает карточки клиентов и их заказы доступом для персонала. Управление ролями и блокировками доступно администраторам. */
@RestController
@RequestMapping("/api")
public class AccountController {
    /** Ведёт справочник клиентов и управляет доступом пользователей. */
    private final AccountService accounts;
    /** Формирует выборку заказов для карточки клиента. */
    private final OrderService orders;

    /**
     * Подключает справочник пользователей и их заказы.
     * @param accounts сервис учётных записей
     * @param orders сервис заказов
     */
    public AccountController(AccountService accounts, OrderService orders) {
        this.accounts = accounts;
        this.orders = orders;
    }

    /**
     * Возвращает варианты для фильтра по ответственному.
     * @return имена и идентификаторы сотрудников и администраторов
     */
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    @GetMapping("/employees")
    public List<Person> employees() { return accounts.employees(); }

    /**
     * Ищет по зарегистрированным клиентам.
     * @param query поиск, фильтры и параметры страницы
     * @return страница клиентов
     */
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    @GetMapping("/clients")
    public PageResult<Client> clients(@ModelAttribute UsersQuery query) { return accounts.clients(query); }

    /**
     * Возвращает карточку клиента с числом заказов.
     * @param id идентификатор клиента
     * @return карточка клиента
     */
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    @GetMapping("/clients/{id}")
    public Client client(@PathVariable Long id) { return accounts.client(id); }

    /**
     * Проверяет, что учётная запись принадлежит клиенту, и ищет среди его заказов.
     * @param actor сотрудник или администратор
     * @param id идентификатор клиента
     * @param query фильтры и параметры страницы
     * @return страница заказов клиента
     */
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    @GetMapping("/clients/{id}/orders")
    public PageResult<Entry> clientOrders(@AuthenticationPrincipal SessionUser actor, @PathVariable Long id,
                                         @ModelAttribute OrdersQuery query) {
        accounts.client(id);
        return orders.search(actor, query, id);
    }

    /**
     * Ищет по учётным записям всех ролей.
     * @param query поиск, фильтры и параметры страницы
     * @return страница профилей
     */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/users")
    public PageResult<Account> users(@ModelAttribute UsersQuery query) { return accounts.search(query); }

    /**
     * Читает профиль учётной записи для управления пользователями.
     * @param id идентификатор учётной записи
     * @return профиль пользователя
     */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/users/{id}")
    public Account user(@PathVariable Long id) { return accounts.account(id); }

    /**
     * Меняет роль указанной учётной записи.
     * @param actor администратор
     * @param id идентификатор изменяемой записи
     * @param input новая роль
     * @return обновлённый профиль
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/users/{id}/role")
    public Account role(@AuthenticationPrincipal SessionUser actor, @PathVariable Long id, @Valid @RequestBody RoleChange input) {
        return accounts.changeRole(actor, id, input.role());
    }

    /**
     * Изменяет признак активности учётной записи.
     * @param actor администратор
     * @param id идентификатор изменяемой записи
     * @param input признак активности
     * @return обновлённый профиль
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/users/{id}/enabled")
    public Account enabled(@AuthenticationPrincipal SessionUser actor, @PathVariable Long id,
                           @Valid @RequestBody EnabledChange input) {
        return accounts.changeEnabled(actor, id, input.enabled());
    }

    /**
     * Передаёт удаление в сервис, который проверяет связи с заказами.
     * @param actor администратор
     * @param id идентификатор удаляемой записи
     */
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal SessionUser actor, @PathVariable Long id) { accounts.delete(actor, id); }
}
