package com.cleanflow.dto;

import com.cleanflow.dto.OrderDto.Entry;
import com.cleanflow.repository.StatisticsRepository.*;
import java.time.LocalDate;
import java.util.List;

/** REST-представления статистики для главной страницы и отчёта. */
public final class StatisticsDto {
    /** Объединяет контракты статистики без создания экземпляра. */
    private StatisticsDto() {}

    /**
     * Отчёт с выбранными границами и данными для графиков.
     * @param users общее число учётных записей за всё время
     * @param clients общее число клиентов за всё время
     * @param from начальная дата периода или {@code null}
     * @param to конечная дата периода или {@code null}
     * @param totals итоги по заказам за период
     * @param statuses распределение по статусам
     * @param daily динамика по московским датам
     * @param popular наиболее востребованные услуги
     */
    public record Report(long users, long clients, LocalDate from, LocalDate to, Totals totals,
                         List<StatusCount> statuses, List<DayCount> daily, List<ServiceCount> popular) {}
    /**
     * Сводка для главной страницы с учётом роли.
     * @param totals итоговые показатели заказов в пределах доступа
     * @param statuses число заказов по статусам
     * @param daily дневная динамика для персонала
     * @param recent последние созданные заказы
     * @param upcoming ближайшие сроки для клиента
     */
    public record Dashboard(Totals totals, List<StatusCount> statuses, List<DayCount> daily, List<Entry> recent,
                            List<Entry> upcoming) {}
    /** Варианты периода отчёта. Для {@code CUSTOM} пользователь задаёт обе даты. */
    public enum Period {
        /** Последние семь календарных дней, включая сегодняшний. */
        WEEK,
        /** Последние тридцать календарных дней, включая сегодняшний. */
        MONTH_30,
        /** Месяц от первого числа до сегодняшней даты. */
        MONTH,
        /** Все даты оформления. */
        ALL,
        /** Период с обеими границами из параметров запроса. */
        CUSTOM
    }
}
