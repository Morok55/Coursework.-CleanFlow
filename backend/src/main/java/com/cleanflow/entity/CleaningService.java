package com.cleanflow.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** Услуга каталога с текущей ценой и нормативным сроком. При оформлении эти параметры сохраняются в позиции заказа. */
@Entity
@Table(name = "services")
public class CleaningService extends AuditedEntity {
    /** Создаёт позицию каталога, которую заполняет сервис или Hibernate. */
    public CleaningService() {}
    /** Категория, к которой относится услуга. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    public Category category;
    /** Название услуги в каталоге. */
    public String name;
    /** Описание услуги для поиска и отображения. */
    public String description;
    /** Текущая цена за одно изделие. */
    public BigDecimal price;
    /** Нормативное число календарных дней. */
    public int durationDays;
    /** Доступность услуги в пользовательском каталоге и для добавления в заказ. */
    public boolean active;

    /**
     * Проверяет доступность услуги для добавления в заказ.
     * @return признак активности
     */
    public boolean isActive() {
        return active;
    }

    /**
     * Читает название для новой позиции заказа.
     * @return текущее название услуги
     */
    public String getName() {
        return name;
    }

    /**
     * Читает цену для сохранения в позиции заказа.
     * @return текущая цена за изделие
     */
    public BigDecimal getPrice() {
        return price;
    }

    /**
     * Читает норматив для расчёта срока заказа.
     * @return длительность в календарных днях
     */
    public int getDurationDays() {
        return durationDays;
    }
}
