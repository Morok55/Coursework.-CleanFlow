package com.cleanflow.controller;

import com.cleanflow.dto.StatisticsDto.*;
import com.cleanflow.security.SessionUser;
import com.cleanflow.service.StatisticsService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Отдаёт сводку для главной страницы и отчёт по выбранному периоду для персонала. */
@RestController
@RequestMapping("/api")
public class StatisticsController {
    /** Формирует отчёт и сводку главной страницы. */
    private final StatisticsService statistics;

    /**
     * Подключает отчёты к REST API.
     * @param statistics сервис статистики
     */
    public StatisticsController(StatisticsService statistics) {
        this.statistics = statistics;
    }

    /**
     * Формирует сводку в пределах роли пользователя.
     * @param user пользователь сессии
     * @return показатели главной страницы
     */
    @GetMapping("/dashboard")
    public Dashboard dashboard(@AuthenticationPrincipal SessionUser user) { return statistics.dashboard(user); }

    /**
     * Отдаёт статистику для предустановленного или заданного вручную периода.
     * @param period вариант периода
     * @param from дата начала произвольного периода
     * @param to дата окончания произвольного периода
     * @return сводные показатели и ряды для графиков
     */
    @PreAuthorize("hasAnyRole('EMPLOYEE','ADMIN')")
    @GetMapping("/statistics")
    public Report report(@RequestParam(defaultValue = "MONTH_30") Period period,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return statistics.report(period, from, to);
    }
}
