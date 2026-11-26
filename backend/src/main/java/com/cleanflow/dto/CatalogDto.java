package com.cleanflow.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/** Входные данные и REST-представления категорий и услуг. */
public final class CatalogDto {
    /** Объединяет контракты каталога без создания экземпляра. */
    private CatalogDto() {}

    /**
     * Входные данные для сохранения категории.
     * @param name название категории
     * @param description описание для каталога
     */
    public record CategoryInput(@NotBlank @Size(max = 100) String name, @Size(max = 600) String description) {}
    /**
     * Категория каталога с числом услуг.
     * @param id идентификатор категории
     * @param name название
     * @param description описание
     * @param serviceCount число связанных услуг
     */
    public record CategoryView(Long id, String name, String description, long serviceCount) {}
    /**
     * Данные для сохранения услуги в каталоге.
     * @param categoryId идентификатор категории
     * @param name название услуги
     * @param description описание
     * @param price текущая цена за единицу
     * @param durationDays нормативный срок в календарных днях
     * @param active доступность для новых позиций
     */
    public record ServiceInput(@NotNull @Positive Long categoryId, @NotBlank @Size(max = 120) String name,
            @Size(max = 1000) String description, @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @NotNull @Min(1) @Max(365) Integer durationDays, @NotNull Boolean active) {}
    /**
     * Представление услуги с названием категории для интерфейса.
     * @param id идентификатор услуги
     * @param categoryId идентификатор категории
     * @param categoryName название категории
     * @param name название услуги
     * @param description описание
     * @param price цена за единицу
     * @param durationDays нормативный срок в днях
     * @param active доступность для новых позиций
     */
    public record ServiceView(Long id, Long categoryId, String categoryName, String name, String description,
                              BigDecimal price, int durationDays, boolean active) {}
    /**
     * Запрос на изменение доступности услуги.
     * @param active признак доступности после изменения
     */
    public record ActiveChange(@NotNull Boolean active) {}
}
