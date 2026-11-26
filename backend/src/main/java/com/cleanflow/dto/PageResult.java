package com.cleanflow.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Страница результатов в стабильном формате REST API.
 * @param <T> тип строки списка
 * @param content строки текущей страницы
 * @param page номер страницы с нуля
 * @param size запрошенный размер страницы
 * @param totalElements число строк по всем страницам
 * @param totalPages число страниц
 */
public record PageResult<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    /**
     * Копирует результаты и метаданные пагинации Spring Data.
     * @param <T> тип строки списка
     * @param page страница Spring Data
     * @return страница в формате REST API
     */
    public static <T> PageResult<T> of(Page<T> page) {
        return new PageResult<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
