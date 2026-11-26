package com.cleanflow.entity;

import jakarta.persistence.*;
import com.cleanflow.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Заказ с клиентом, сроками, текущим статусом и итоговой стоимостью. Позиции и история принадлежат заказу. */
@Entity(name = "CleaningOrder")
@Table(name = "orders")
public class Order extends AuditedEntity {
    /** Создаёт заказ с пустыми списками позиций и истории. */
    public Order() {}
    /** Номер из последовательности базы для показа пользователю. */
    public String orderNumber;
    /** Владелец заказа. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id")
    public User client;
    /** Ответственный сотрудник после принятия заказа. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    public User employee;
    /** Текущее состояние заказа. */
    @Enumerated(EnumType.STRING)
    public OrderStatus status;
    /** Сумма стоимостей сохранённых позиций. */
    public BigDecimal totalAmount;
    /** Комментарий к заказу целиком. */
    public String comment;
    /** Время принятия заказа. */
    public Instant acceptedAt;
    /** Плановая дата готовности по Москве. */
    public LocalDate dueDate;
    /** Фактическое время готовности. */
    public Instant readyAt;
    /** Время выдачи заказа. */
    public Instant completedAt;
    /** Позиции в порядке идентификаторов. Исключение позиции из состава приводит к её удалению. */
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    public List<OrderItem> items = new ArrayList<>();
    /** История в порядке времени события и идентификатора при одинаковом времени. */
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    public List<OrderStatusHistory> history = new ArrayList<>();
}
