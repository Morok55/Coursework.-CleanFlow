package com.cleanflow.repository;

import com.cleanflow.enums.OrderStatus;
import static com.cleanflow.specification.QuerySupport.start;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Repository;

/** Агрегаты выполняются в PostgreSQL без загрузки всех заказов в память. */
@Repository
public class StatisticsRepository {
    /** Условия по полуоткрытому диапазону дат и, при наличии, идентификатору клиента. */
    private static final String WINDOW = " " + """
         o.created_at >= coalesce(cast(:from as timestamptz), '-infinity'::timestamptz)
         and o.created_at < coalesce(cast(:until as timestamptz), 'infinity'::timestamptz)
         and (cast(:client as bigint) is null or o.client_id = cast(:client as bigint))
        """;
    /** Выполняет параметризованные запросы PostgreSQL. */
    private final JdbcClient db;

    /**
     * Подключает исполнение статистических запросов.
     * @param db JDBC-клиент приложения
     */
    public StatisticsRepository(JdbcClient db) {
        this.db = db;
    }

    /**
     * Сводные показатели по заказам выбранного периода.
     * @param totalOrders число заказов
     * @param overdue число просроченных заказов в статусах принятия или обработки
     * @param averageHours среднее время от принятия до готовности в часах или {@code null}
     * @param sumCompleted суммарная стоимость выданных заказов
     * @param averageCompleted средняя стоимость выданного заказа или {@code null}
     * @param minCompleted минимальная стоимость выданного заказа или {@code null}
     * @param maxCompleted максимальная стоимость выданного заказа или {@code null}
     */
    public record Totals(long totalOrders, long overdue, BigDecimal averageHours, BigDecimal sumCompleted,
                         BigDecimal averageCompleted, BigDecimal minCompleted, BigDecimal maxCompleted) {}
    /**
     * Число заказов в одном статусе.
     * @param status текущий статус заказов
     * @param value число заказов
     */
    public record StatusCount(OrderStatus status, long value) {}
    /**
     * Число оформленных заказов за календарный день.
     * @param day дата по Москве
     * @param value число заказов
     */
    public record DayCount(LocalDate day, long value) {}
    /**
     * Показатель популярности услуги.
     * @param name текущее название услуги в каталоге
     * @param value число изделий в неотменённых заказах
     */
    public record ServiceCount(String name, long value) {}

    /**
     * Считает просрочку на указанную дату и среднее время от принятия до готовности. Стоимость агрегирует только для выданных заказов.
     * @param from первая дата оформления включительно или {@code null}
     * @param to последняя дата оформления включительно или {@code null}
     * @param today дата по Москве для проверки просрочки
     * @param client идентификатор клиента или {@code null} для всех заказов
     * @return общие показатели и показатели выданных заказов
     */
    public Totals totals(LocalDate from, LocalDate to, LocalDate today, Long client) {
        return window("""
            select count(*) as total,
                   count(*) filter (where o.status in ('ACCEPTED', 'IN_PROGRESS') and o.due_date < :today) as overdue,
                   round(cast(avg(extract(epoch from (o.ready_at - o.accepted_at)) / 3600) as numeric), 1) as hours,
                   coalesce(sum(o.total_amount) filter (where o.status = 'COMPLETED'), 0) as amount,
                   round(avg(o.total_amount) filter (where o.status = 'COMPLETED'), 2) as average,
                   min(o.total_amount) filter (where o.status = 'COMPLETED') as minimum,
                   max(o.total_amount) filter (where o.status = 'COMPLETED') as maximum
              from orders o where """ + WINDOW, from, to, client)
            .param("today", today).query((row, i) -> new Totals(row.getLong("total"), row.getLong("overdue"),
                    row.getBigDecimal("hours"), row.getBigDecimal("amount"), row.getBigDecimal("average"),
                    row.getBigDecimal("minimum"), row.getBigDecimal("maximum"))).single();
    }

    /**
     * Группирует заказы по их текущему статусу.
     * @param from первая дата оформления включительно или {@code null}
     * @param to последняя дата оформления включительно или {@code null}
     * @param client идентификатор клиента или {@code null} для всех заказов
     * @return статусы, по которым есть заказы
     */
    public List<StatusCount> statuses(LocalDate from, LocalDate to, Long client) {
        return window("select o.status, count(*) from orders o where " + WINDOW + " group by o.status", from, to, client)
            .query((row, i) -> new StatusCount(OrderStatus.valueOf(row.getString(1)), row.getLong(2))).list();
    }

    /**
     * Группирует оформленные заказы по московской календарной дате.
     * @param from первая дата оформления включительно или {@code null}
     * @param to последняя дата оформления включительно или {@code null}
     * @return даты с оформленными заказами в хронологическом порядке
     */
    public List<DayCount> days(LocalDate from, LocalDate to) {
        return window("""
            select (o.created_at at time zone 'Europe/Moscow')::date as day, count(*)
            from orders o where """ + WINDOW + " group by day order by day", from, to, null)
            .query((row, i) -> new DayCount(row.getObject(1, LocalDate.class), row.getLong(2))).list();
    }

    /**
     * Ранжирует услуги по числу изделий в позициях неотменённых заказов.
     * @param from первая дата оформления включительно или {@code null}
     * @param to последняя дата оформления включительно или {@code null}
     * @return до восьми услуг в порядке убывания числа изделий
     */
    public List<ServiceCount> popular(LocalDate from, LocalDate to) {
        return window("""
            select s.name, sum(i.quantity) as quantity
            from orders o join order_items i on i.order_id = o.id join services s on s.id = i.service_id
            where o.status <> 'CANCELLED' and """ + WINDOW + """
             group by s.id, s.name order by quantity desc, s.name limit 8
            """, from, to, null)
            .query((row, i) -> new ServiceCount(row.getString(1), row.getLong(2))).list();
    }

    /**
     * Преобразует даты по Москве в границы UTC. Исключающая граница начала следующего дня охватывает последний день целиком.
     * @param sql SQL с именованными параметрами
     * @param from первый день включительно или {@code null}
     * @param to последний день включительно или {@code null}
     * @param client идентификатор клиента или {@code null}
     * @return запрос с установленными параметрами
     */
    private JdbcClient.StatementSpec window(@NonNull String sql, LocalDate from, LocalDate to, Long client) {
        return db.sql(sql).param("from", from == null ? null : start(from).atOffset(ZoneOffset.UTC))
            .param("until", to == null ? null : start(to.plusDays(1)).atOffset(ZoneOffset.UTC)).param("client", client);
    }
}
