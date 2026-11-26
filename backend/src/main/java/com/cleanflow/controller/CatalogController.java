package com.cleanflow.controller;

import com.cleanflow.dto.CatalogDto.*;
import com.cleanflow.dto.PageResult;
import com.cleanflow.security.SessionUser;
import com.cleanflow.service.CatalogService;
import com.cleanflow.specification.QuerySupport.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** REST API каталога. Чтение учитывает роль пользователя, а изменения справочников доступны администраторам. */
@RestController
@RequestMapping("/api")
public class CatalogController {
    /** Фильтрует каталог и применяет правила изменения категорий и услуг. */
    private final CatalogService catalog;

    /**
     * Создаёт REST-контроллер справочника.
     * @param catalog сервис категорий и услуг
     */
    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    /**
     * Ищет по каталогу категорий.
     * @param query поиск и параметры страницы
     * @return страница категорий
     */
    @GetMapping("/categories")
    public PageResult<CategoryView> categories(@ModelAttribute CategoriesQuery query) { return catalog.categories(query); }

    /**
     * Возвращает категорию с числом услуг.
     * @param id идентификатор категории
     * @return карточка категории
     */
    @GetMapping("/categories/{id}")
    public CategoryView category(@PathVariable Long id) { return catalog.category(id); }

    /**
     * Добавляет категорию через административный API.
     * @param input название и описание
     * @return созданная категория
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryView createCategory(@Valid @RequestBody CategoryInput input) { return catalog.saveCategory(null, input); }

    /**
     * Сохраняет изменения категории.
     * @param id идентификатор категории
     * @param input новые название и описание
     * @return обновлённая категория
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/categories/{id}")
    public CategoryView updateCategory(@PathVariable Long id, @Valid @RequestBody CategoryInput input) {
        return catalog.saveCategory(id, input);
    }

    /**
     * Запрашивает удаление категории без услуг.
     * @param id идентификатор категории
     */
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) { catalog.deleteCategory(id); }

    /**
     * Фильтрует каталог в пределах видимости текущей роли.
     * @param query поиск, фильтры и параметры страницы
     * @param user пользователь сессии
     * @return страница доступных услуг
     */
    @GetMapping("/services")
    public PageResult<ServiceView> services(@ModelAttribute ServicesQuery query, @AuthenticationPrincipal SessionUser user) {
        return catalog.services(query, user.role());
    }

    /**
     * Возвращает карточку доступной услуги.
     * @param id идентификатор услуги
     * @param user пользователь сессии
     * @return карточка услуги
     */
    @GetMapping("/services/{id}")
    public ServiceView service(@PathVariable Long id, @AuthenticationPrincipal SessionUser user) {
        return catalog.service(id, user.role());
    }

    /**
     * Добавляет услугу в выбранную категорию.
     * @param input параметры новой услуги
     * @return созданная услуга
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/services")
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceView createService(@Valid @RequestBody ServiceInput input) { return catalog.saveService(null, input); }

    /**
     * Обновляет параметры услуги в каталоге.
     * @param id идентификатор услуги
     * @param input актуальные параметры услуги
     * @return обновлённая услуга
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/services/{id}")
    public ServiceView updateService(@PathVariable Long id, @Valid @RequestBody ServiceInput input) {
        return catalog.saveService(id, input);
    }

    /**
     * Меняет доступность услуги для новых заказов.
     * @param id идентификатор услуги
     * @param input новый признак активности
     * @return обновлённая услуга
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/services/{id}/active")
    public ServiceView active(@PathVariable Long id, @Valid @RequestBody ActiveChange input) {
        return catalog.active(id, input.active());
    }

    /**
     * Запрашивает удаление услуги, которая ещё не используется в заказах.
     * @param id идентификатор услуги
     */
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/services/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteService(@PathVariable Long id) { catalog.deleteService(id); }
}
