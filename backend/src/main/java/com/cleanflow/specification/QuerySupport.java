package com.cleanflow.specification;

import com.cleanflow.enums.*;
import com.cleanflow.exception.ApiException;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.*;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.*;
import org.springframework.lang.NonNull;

/** Общие ограничения параметров списков и безопасный поиск по подстроке. */
public final class QuerySupport {
    /** Часовой пояс для сроков готовности и группировки заказов по дням. */
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Europe/Moscow");

    /** Объединяет статические операции фильтрации и пагинации. */
    private QuerySupport() {}

    /**
     * Параметры списка учётных записей.
     * @param q подстрока ФИО, email или телефона
     * @param role фильтр по роли
     * @param enabled фильтр по активности
     * @param page номер страницы с нуля
     * @param size размер страницы
     * @param sort поле сортировки
     * @param direction направление сортировки
     */
    public record UsersQuery(String q, Role role, Boolean enabled, Integer page, Integer size, String sort, String direction) {}
    /**
     * Параметры списка категорий.
     * @param q подстрока названия или описания
     * @param page номер страницы с нуля
     * @param size размер страницы
     * @param sort поле сортировки
     * @param direction направление сортировки
     */
    public record CategoriesQuery(String q, Integer page, Integer size, String sort, String direction) {}
    /**
     * Параметры фильтрации каталога услуг.
     * @param q подстрока названия или описания
     * @param categoryId идентификатор категории
     * @param minPrice нижняя граница цены
     * @param maxPrice верхняя граница цены
     * @param maxDays максимальный срок в днях
     * @param active фильтр доступности, применяемый для администратора
     * @param page номер страницы с нуля
     * @param size размер страницы
     * @param sort поле сортировки
     * @param direction направление сортировки
     */
    public record ServicesQuery(String q, Long categoryId, BigDecimal minPrice, BigDecimal maxPrice, Integer maxDays,
                                Boolean active, Integer page, Integer size, String sort, String direction) {}
    /**
     * Параметры заказов с отдельными диапазонами оформления и готовности.
     * @param q подстрока номера, услуги или имени клиента для персонала
     * @param status текущий статус
     * @param from дата оформления от
     * @param to дата оформления до включительно
     * @param minPrice нижняя граница стоимости
     * @param maxPrice верхняя граница стоимости
     * @param dueFrom начало диапазона плановой готовности
     * @param dueTo конец диапазона плановой готовности включительно
     * @param employeeId идентификатор ответственного для фильтра персонала
     * @param page номер страницы с нуля
     * @param size размер страницы
     * @param sort поле сортировки
     * @param direction направление сортировки
     */
    public record OrdersQuery(String q, OrderStatus status, LocalDate from, LocalDate to, BigDecimal minPrice,
                              BigDecimal maxPrice, LocalDate dueFrom, LocalDate dueTo, Long employeeId,
                              Integer page, Integer size, String sort, String direction) {}

    /**
     * Проверяет параметры страницы и разрешённые поля сортировки. Добавляет идентификатор как дополнительный ключ для устойчивого порядка.
     * @param number номер страницы с нуля или {@code null}
     * @param size размер страницы или {@code null}
     * @param sort поле сортировки или {@code null}
     * @param direction направление или {@code null}
     * @param allowed разрешённые поля для данного списка
     * @param defaultSort поле по умолчанию
     * @return проверенный запрос страницы
     * @throws ApiException если номер, размер или сортировка недопустимы
     */
    @NonNull
    public static PageRequest page(Integer number, Integer size, String sort, String direction,
                                   Set<String> allowed, String defaultSort) {
        int index = number == null ? 0 : number;
        int count = size == null ? 10 : size;
        String field = sort == null || sort.isBlank() ? defaultSort : sort;
        if (index < 0 || index > 1_000_000 || !Set.of(10, 20, 50).contains(count) || !allowed.contains(field)) {
            throw ApiException.invalid("Проверьте параметры страницы и сортировки");
        }
        String order = direction == null ? (field.equals("createdAt") ? "desc" : "asc") : direction;
        if (!order.equalsIgnoreCase("asc") && !order.equalsIgnoreCase("desc")) {
            throw ApiException.invalid("Укажите допустимое направление сортировки");
        }
        return PageRequest.of(index, count, Sort.by(Sort.Direction.fromString(order), field).and(Sort.by("id")));
    }

    /**
     * Нормализует поисковую строку для сравнения без учёта регистра.
     * @param value исходная строка или {@code null}
     * @return поисковый текст без пробелов по краям или пустая строка
     */
    public static String text(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Строит условие LIKE для буквального поиска подстроки. Экранирует символы шаблона, введённые пользователем.
     * @param cb построитель условий JPA
     * @param expression текстовое поле
     * @param search искомая подстрока
     * @return условие поиска без учёта регистра
     */
    public static Predicate contains(CriteriaBuilder cb, Expression<String> expression, String search) {
        String escaped = text(search).replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return cb.like(cb.lower(expression), "%" + escaped + "%", '!');
    }

    /**
     * Проверяет порядок границ, если заданы обе.
     * @param <T> сравнимый тип границ
     * @param from нижняя граница
     * @param to верхняя граница
     * @param label название диапазона для сообщения
     * @throws ApiException если нижняя граница больше верхней
     */
    public static <T extends Comparable<T>> void range(T from, T to, String label) {
        if (from != null && to != null && from.compareTo(to) > 0) {
            throw ApiException.invalid("Проверьте диапазон " + label);
        }
    }

    /**
     * Проверяет порядок и неотрицательность границ цены.
     * @param from минимальная цена или {@code null}
     * @param to максимальная цена или {@code null}
     * @throws ApiException если цена отрицательна или границы перепутаны
     */
    public static void prices(BigDecimal from, BigDecimal to) {
        range(from, to, "стоимости");
        if ((from != null && from.signum() < 0) || (to != null && to.signum() < 0)) {
            throw ApiException.invalid("Стоимость не может быть отрицательной");
        }
    }

    /**
     * Преобразует начало московского дня в абсолютное время для запросов.
     * @param date московская календарная дата
     * @return момент начала дня
     */
    public static Instant start(LocalDate date) {
        return date.atStartOfDay(BUSINESS_ZONE).toInstant();
    }

    /**
     * Определяет текущую дату по часовому поясу химчистки.
     * @return сегодняшняя дата по Москве
     */
    public static LocalDate today() {
        return LocalDate.now(BUSINESS_ZONE);
    }

    /**
     * Определяет московскую календарную дату события.
     * @param instant момент события
     * @return дата по Москве
     */
    public static LocalDate date(Instant instant) {
        return instant.atZone(BUSINESS_ZONE).toLocalDate();
    }
}
