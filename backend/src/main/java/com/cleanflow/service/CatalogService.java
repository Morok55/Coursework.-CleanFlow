package com.cleanflow.service;

import com.cleanflow.dto.CatalogDto.*;
import com.cleanflow.dto.PageResult;
import com.cleanflow.entity.*;
import com.cleanflow.enums.Role;
import com.cleanflow.exception.ApiException;
import com.cleanflow.repository.*;
import static com.cleanflow.specification.QuerySupport.*;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Справочник категорий и услуг с проверкой связей при удалении. */
@Service
@Transactional(readOnly = true)
public class CatalogService {
    /** Хранилище категорий и проверка их названий. */
    private final CategoryRepository categories;
    /** Хранилище услуг и подсчёт позиций по категориям. */
    private final CleaningServiceRepository services;
    /** Проверяет использование услуги в заказах перед удалением. */
    private final OrderRepository orders;

    /**
     * Подключает хранилища каталога и заказов.
     * @param categories категории каталога
     * @param services услуги каталога
     * @param orders заказы для проверки связей
     */
    public CatalogService(CategoryRepository categories, CleaningServiceRepository services, OrderRepository orders) {
        this.categories = categories;
        this.services = services;
        this.orders = orders;
    }

    /**
     * Ищет категории по названию и описанию и дополняет результаты числом услуг.
     * @param query поисковая строка и параметры страницы
     * @return страница категорий
     */
    public PageResult<CategoryView> categories(CategoriesQuery query) {
        Specification<Category> spec = (root, q, cb) -> text(query.q()).isEmpty() ? cb.conjunction() :
                cb.or(contains(cb, root.get("name"), query.q()), contains(cb, root.get("description"), query.q()));
        return PageResult.of(categories.findAll(spec, page(query.page(), query.size(), query.sort(), query.direction(),
                Set.of("name"), "name")).map(this::view));
    }

    /**
     * Возвращает категорию с числом услуг.
     * @param id идентификатор категории
     * @return карточка категории
     * @throws ApiException если категория не найдена
     */
    public CategoryView category(Long id) {
        return view(findCategory(id));
    }

    /**
     * Сохраняет категорию с уникальным названием без учёта регистра.
     * @param id идентификатор категории или {@code null} при создании
     * @param input название и описание
     * @return сохранённая категория
     * @throws ApiException если название занято или категория для обновления не найдена
     */
    @Transactional
    public CategoryView saveCategory(Long id, CategoryInput input) {
        var category = id == null ? new Category() : findCategory(id);
        String name = input.name().strip();
        if (!name.equalsIgnoreCase(category.name) && categories.existsByNameIgnoreCase(name)) {
            throw ApiException.conflict("Категория с таким названием уже существует");
        }
        category.name = name;
        category.description = input.description();
        return view(categories.saveAndFlush(category));
    }

    /**
     * Удаляет категорию, в которой больше нет услуг.
     * @param id идентификатор категории
     * @throws ApiException если категория не найдена или используется услугами
     */
    @Transactional
    public void deleteCategory(Long id) {
        var category = findCategory(id);
        if (services.countByCategoryId(id) > 0) throw ApiException.conflict("Сначала перенесите или удалите услуги категории");
        categories.delete(category);
        categories.flush();
    }

    /**
     * Фильтрует и сортирует каталог. Неактивные услуги видит только администратор.
     * @param query поиск, фильтры и параметры страницы
     * @param role роль текущего пользователя
     * @return страница услуг
     * @throws ApiException если параметры цены, срока или страницы недопустимы
     */
    public PageResult<ServiceView> services(ServicesQuery query, Role role) {
        prices(query.minPrice(), query.maxPrice());
        if (query.maxDays() != null && query.maxDays() < 1) throw ApiException.invalid("Срок должен быть положительным");
        Boolean active = role == Role.ADMIN ? query.active() : Boolean.TRUE;
        Specification<CleaningService> spec = (root, q, cb) -> cb.and(
            active == null ? cb.conjunction() : cb.equal(root.get("active"), active),
            query.categoryId() == null ? cb.conjunction() : cb.equal(root.get("category").get("id"), query.categoryId()),
            query.minPrice() == null ? cb.conjunction() : cb.ge(root.get("price"), query.minPrice()),
            query.maxPrice() == null ? cb.conjunction() : cb.le(root.get("price"), query.maxPrice()),
            query.maxDays() == null ? cb.conjunction() : cb.le(root.get("durationDays"), query.maxDays()),
            text(query.q()).isEmpty() ? cb.conjunction() : cb.or(
                contains(cb, root.get("name"), query.q()), contains(cb, root.get("description"), query.q())));
        return PageResult.of(services.findAll(spec, page(query.page(), query.size(), query.sort(), query.direction(),
                Set.of("name", "price", "durationDays"), "name")).map(this::view));
    }

    /**
     * Читает карточку услуги с учётом доступности для роли.
     * @param id идентификатор услуги
     * @param role роль текущего пользователя
     * @return карточка услуги
     * @throws ApiException если услуга отсутствует или скрыта для этой роли
     */
    public ServiceView service(Long id, Role role) {
        var service = findService(id);
        if (!service.active && role != Role.ADMIN) throw ApiException.missing("Услуга не найдена");
        return view(service);
    }

    /**
     * Сохраняет данные каталога. Сохранённые цены и названия в заказах остаются прежними.
     * @param id идентификатор услуги или {@code null} при создании
     * @param input категория и параметры услуги
     * @return сохранённая услуга
     * @throws ApiException если услуга или её категория не найдены
     */
    @Transactional
    public ServiceView saveService(Long id, ServiceInput input) {
        var service = id == null ? new CleaningService() : findService(id);
        service.category = findCategory(input.categoryId());
        service.name = input.name().strip();
        service.description = input.description();
        service.price = input.price();
        service.durationDays = input.durationDays();
        service.active = input.active();
        return view(services.saveAndFlush(service));
    }

    /**
     * Меняет доступность услуги для новых заказов.
     * @param id идентификатор услуги
     * @param active признак доступности
     * @return обновлённая услуга
     * @throws ApiException если услуга не найдена
     */
    @Transactional
    public ServiceView active(Long id, boolean active) {
        var service = findService(id);
        service.active = active;
        return view(services.saveAndFlush(service));
    }

    /**
     * Удаляет услугу, на которую не ссылаются позиции заказов.
     * @param id идентификатор услуги
     * @throws ApiException если услуга не найдена или уже используется
     */
    @Transactional
    public void deleteService(Long id) {
        var service = findService(id);
        if (orders.existsByItemsServiceId(id)) throw ApiException.conflict("Услуга используется в заказах. Деактивируйте её");
        services.delete(service);
        services.flush();
    }

    /**
     * Загружает категорию по ключу.
     * @param id идентификатор категории
     * @return найденная категория
     * @throws ApiException если категория отсутствует
     */
    @NonNull
    private Category findCategory(long id) {
        var category = categories.findById(id).orElse(null);
        if (category == null) throw ApiException.missing("Категория не найдена");
        return category;
    }

    /**
     * Загружает услугу без проверки её видимости.
     * @param id идентификатор услуги
     * @return найденная услуга
     * @throws ApiException если услуга отсутствует
     */
    @NonNull
    private CleaningService findService(long id) {
        var service = services.findById(id).orElse(null);
        if (service == null) throw ApiException.missing("Услуга не найдена");
        return service;
    }

    /**
     * Добавляет число услуг к представлению категории.
     * @param category категория каталога
     * @return строка каталога категорий
     */
    private CategoryView view(Category category) {
        return new CategoryView(category.id, category.name, category.description, services.countByCategoryId(category.id));
    }

    /**
     * Добавляет название категории и текущие параметры услуги.
     * @param service услуга каталога
     * @return представление услуги
     */
    private ServiceView view(CleaningService service) {
        var category = service.category;
        return new ServiceView(service.id, category.getId(), category.getName(), service.name, service.description,
                service.price, service.durationDays, service.active);
    }
}
