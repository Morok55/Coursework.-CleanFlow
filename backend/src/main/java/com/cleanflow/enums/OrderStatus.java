package com.cleanflow.enums;

import java.util.List;

/** Статусы заказа и правила переходов между ними. */
public enum OrderStatus {
    /** Заявка ожидает приёмки. */
    NEW,
    /** Назначены ответственный и плановый срок. */
    ACCEPTED,
    /** Изделия находятся в обработке. */
    IN_PROGRESS,
    /** Изделия готовы к выдаче. */
    READY,
    /** Заказ выдан клиенту. */
    COMPLETED,
    /** Заявка или принятый заказ отменены. */
    CANCELLED;

    /**
     * Перечисляет переходы, допустимые для текущего статуса. Сервис отдельно проверяет роль инициатора.
     * @return новые статусы или пустой список для завершённого и отменённого заказа
     */
    public List<OrderStatus> next() {
        return switch (this) {
            case NEW -> List.of(ACCEPTED, CANCELLED);
            case ACCEPTED -> List.of(IN_PROGRESS, CANCELLED);
            case IN_PROGRESS -> List.of(READY);
            case READY -> List.of(COMPLETED);
            case COMPLETED, CANCELLED -> List.of();
        };
    }

    /**
     * Проверяет, позволяет ли статус редактировать состав заказа.
     * @return {@code true} для новой или принятой заявки
     */
    public boolean editable() {
        return this == NEW || this == ACCEPTED;
    }
}
