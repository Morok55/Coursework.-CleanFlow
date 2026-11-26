package com.cleanflow.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Общий первичный ключ и даты аудита для сущностей. Автоматические метки времени ограничены точностью PostgreSQL. */
@MappedSuperclass
public abstract class AuditedEntity {
    /** Оставляет назначение идентификатора и времени вставке через JPA. */
    public AuditedEntity() {}
    /** Ключ, который назначается при вставке строки. */
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    /** Метка первой записи, которую JPA сохраняет без последующих обновлений. */
    @Column(nullable = false, updatable = false)
    public Instant createdAt;
    /** Время последнего изменения. Для учётной записи значение также служит версией доступа в сессии. */
    @Column(nullable = false)
    public Instant updatedAt;

    /**
     * Предоставляет ключ сущности.
     * @return идентификатор или {@code null} до вставки
     */
    public Long getId() {
        return id;
    }

    /** Заполняет метки перед вставкой, сохраняя уже заданную дату создания. */
    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        if (updatedAt == null) updatedAt = createdAt;
    }

    /** Обновляет время изменения с микросекундной точностью, чтобы значение совпадало с сохранённым. */
    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
