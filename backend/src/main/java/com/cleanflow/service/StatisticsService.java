package com.cleanflow.service;

import com.cleanflow.dto.StatisticsDto.*;
import com.cleanflow.dto.OrderDto.Entry;
import com.cleanflow.enums.*;
import com.cleanflow.exception.ApiException;
import com.cleanflow.repository.StatisticsRepository;
import com.cleanflow.repository.StatisticsRepository.*;
import com.cleanflow.repository.UserRepository;
import com.cleanflow.security.SessionUser;
import static com.cleanflow.specification.QuerySupport.*;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Собирает показатели из нескольких запросов в одном снимке данных PostgreSQL. */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class StatisticsService {
    /** Выполняет SQL-агрегирование и формирует выборки для графиков. */
    private final StatisticsRepository stats;
    /** Предоставляет общее число аккаунтов и клиентов. */
    private final UserRepository users;
    /** Загружает доступные пользователю заказы для сводки. */
    private final OrderService orders;

    /**
     * Подключает агрегаты, счётчики пользователей и списки заказов.
     * @param stats репозиторий статистики
     * @param users репозиторий аккаунтов
     * @param orders сервис заказов
     */
    public StatisticsService(StatisticsRepository stats, UserRepository users, OrderService orders) {
        this.stats = stats;
        this.users = users;
        this.orders = orders;
    }

    /**
     * Строит отчёт по датам оформления заказов. Число клиентов и учётных записей считается за всё время.
     *
     * @param period предустановленный или произвольный период
     * @param from первый день произвольного периода включительно
     * @param to последний день произвольного периода включительно
     * @return показатели, статусы, дневная динамика и популярные услуги
     * @throws ApiException если границы произвольного периода неполные или перепутаны
     */
    public Report report(Period period, LocalDate from, LocalDate to) {
        LocalDate today = today();
        switch (period) {
            case WEEK -> { from = today.minusDays(6); to = today; }
            case MONTH_30 -> { from = today.minusDays(29); to = today; }
            case MONTH -> { from = today.withDayOfMonth(1); to = today; }
            case ALL -> { from = null; to = null; }
            case CUSTOM -> {
                if (from == null || to == null) throw ApiException.invalid("Укажите начало и конец периода");
                range(from, to, "дат");
            }
        }
        return new Report(users.count(), users.countByRole(Role.CLIENT), from, to, stats.totals(from, to, today, null),
                statuses(from, to, null), days(from, to), stats.popular(from, to));
    }

    /**
     * Формирует сводку для главной страницы. Клиент видит свои заказы и ближайшие сроки, персонал — все заказы и динамику за семь дней.
     *
     * @param user текущий пользователь
     * @return показатели и списки заказов для его роли
     */
    public Dashboard dashboard(SessionUser user) {
        Long client = user.staff() ? null : user.id();
        LocalDate today = today();
        var recent = orders.search(user, new OrdersQuery(null, null, null, null, null, null, null, null, null,
                0, 10, "createdAt", "desc"), null).content().stream().limit(5).toList();
        List<Entry> upcoming = user.staff() ? List.of() : Stream.of(OrderStatus.ACCEPTED, OrderStatus.IN_PROGRESS)
                .flatMap(status -> orders.search(user, new OrdersQuery(null, status, null, null, null, null, today, null,
                        null, 0, 10, "dueDate", "asc"), null).content().stream())
                .sorted(Comparator.comparing(entry -> entry.dueDate())).limit(5).toList();
        return new Dashboard(stats.totals(null, null, today, client), statuses(null, null, client),
                user.staff() ? days(today.minusDays(6), today) : List.of(), recent, upcoming);
    }

    /**
     * Заполняет отсутствующие статусы нулями и сохраняет порядок перечисления.
     * @param from первый день или {@code null}
     * @param to последний день или {@code null}
     * @param client владелец или {@code null}
     * @return число заказов по каждому статусу
     */
    private List<StatusCount> statuses(LocalDate from, LocalDate to, Long client) {
        var counts = new EnumMap<OrderStatus, Long>(OrderStatus.class);
        stats.statuses(from, to, client).forEach(row -> counts.put(row.status(), row.value()));
        return Arrays.stream(OrderStatus.values()).map(status -> new StatusCount(status, counts.getOrDefault(status, 0L))).toList();
    }

    /**
     * На ограниченном периоде дополняет график днями без заказов.
     * @param from первый день или {@code null}
     * @param to последний день или {@code null}
     * @return ряд количества заказов по дням
     */
    private List<DayCount> days(LocalDate from, LocalDate to) {
        var rows = stats.days(from, to);
        // Для коротких периодов добавляем дни с нулём заказов. В длинных оставляем только дни с заказами.
        if (from == null || to == null || from.plusDays(366).isBefore(to)) return rows;
        var counts = new HashMap<LocalDate, Long>();
        rows.forEach(row -> counts.put(row.day(), row.value()));
        return from.datesUntil(to.plusDays(1)).map(day -> new DayCount(day, counts.getOrDefault(day, 0L))).toList();
    }
}
