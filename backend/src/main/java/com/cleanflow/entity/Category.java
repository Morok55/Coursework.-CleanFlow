package com.cleanflow.entity;

import jakarta.persistence.*;
/** Категория справочника. Служит родительской записью для услуг каталога. */
@Entity
@Table(name = "categories")
public class Category extends AuditedEntity {
    /** Создаёт категорию для заполнения сервисом или загрузки Hibernate. */
    public Category() {}
    /** Название, уникальное без учёта регистра. */
    public String name;
    /** Описание для поиска и отображения каталога. */
    public String description;

    /**
     * Читает название, в том числе через ленивый прокси.
     * @return название категории
     */
    public String getName() {
        return name;
    }
}
