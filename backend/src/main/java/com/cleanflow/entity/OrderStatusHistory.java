package com.cleanflow.entity;

import jakarta.persistence.*;
import com.cleanflow.enums.OrderStatus;
import java.time.Instant;

/** Событие жизненного цикла заказа с автором перехода, временем и комментарием. */
@Entity
@Table(name = "order_status_history")
public class OrderStatusHistory {
    /** Создаёт событие, поля которого заполняет сервис или Hibernate. */
    public OrderStatusHistory() {}
    /** Ключ события, который также определяет порядок при совпадении времени. */
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    /** Заказ, к которому относится событие. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    public Order order;
    /** Пользователь, выполнивший действие. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "changed_by")
    public User changedBy;
    /** Предыдущий статус. Для события создания заявки значение отсутствует. */
    @Enumerated(EnumType.STRING)
    public OrderStatus oldStatus;
    /** Состояние заказа после события. */
    @Enumerated(EnumType.STRING)
    public OrderStatus newStatus;
    /** Комментарий автора к действию. */
    public String comment;
    /** Время события в истории. */
    public Instant changedAt;
}
