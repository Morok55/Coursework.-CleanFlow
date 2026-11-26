package com.cleanflow.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

/** Позиция заказа со снимком названия, цены и срока услуги на момент добавления. */
@Entity
@Table(name = "order_items")
public class OrderItem {
    /** Создаёт позицию для заполнения заказом или Hibernate. */
    public OrderItem() {}
    /** Ключ для сопоставления сохранённой позиции при редактировании. */
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    /** Заказ, которому принадлежит позиция. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    public Order order;
    /** Ссылка на исходную услугу каталога. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id")
    public CleaningService service;
    /** Название услуги на момент добавления. */
    public String serviceName;
    /** Число одинаковых изделий в позиции. */
    public int quantity;
    /** Цена за одно изделие на момент добавления. */
    public BigDecimal unitPrice;
    /** Нормативный срок на момент добавления. */
    public int durationDays;
    /** Примечание к изделиям этой позиции. */
    public String itemDescription;

    /**
     * Считает стоимость позиции по сохранённой цене за единицу.
     * @return произведение цены и количества без округления
     */
    public BigDecimal subtotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
