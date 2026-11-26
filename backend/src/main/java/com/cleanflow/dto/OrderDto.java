package com.cleanflow.dto;

import com.cleanflow.enums.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Контракты заявок, заказов и истории статусов. Сохраняемые сущности преобразуются в отдельные представления для интерфейса. */
public final class OrderDto {
    /** Объединяет контракты заказов без создания экземпляра. */
    private OrderDto() {}

    /**
     * Входные данные позиции. Если идентификатор отсутствует, сервис создаёт новую позицию по каталогу.
     * @param id идентификатор существующей позиции или {@code null}
     * @param serviceId идентификатор услуги
     * @param quantity число изделий
     * @param itemDescription описание изделий
     */
    public record ItemInput(@Positive Long id, @NotNull @Positive Long serviceId,
                            @NotNull @Min(1) @Max(999) Integer quantity, @Size(max = 600) String itemDescription) {}
    /**
     * Данные создания или замены состава заказа.
     * @param clientId клиент, которого выбирает персонал при оформлении
     * @param items полный состав после сохранения
     * @param comment комментарий к заказу
     * @param dueDate плановый срок для редактирования принятого заказа
     */
    public record Write(@Positive Long clientId, @NotEmpty @Size(max = 100) List<@NotNull @Valid ItemInput> items,
                        @Size(max = 1000) String comment, LocalDate dueDate) {}
    /**
     * Параметры перехода между статусами заказа.
     * @param status целевой статус
     * @param dueDate необязательная дата готовности при принятии
     * @param comment комментарий к событию истории
     */
    public record StatusChange(@NotNull OrderStatus status, LocalDate dueDate, @Size(max = 600) String comment) {}
    /**
     * Минимальные сведения об участнике заказа.
     * @param id идентификатор пользователя
     * @param fullName полное имя
     */
    public record Person(Long id, String fullName) {}
    /**
     * Строка списка заказов.
     * @param id идентификатор заказа
     * @param orderNumber номер для клиента и персонала
     * @param client владелец заказа
     * @param employee ответственный или {@code null}
     * @param status текущий статус
     * @param totalAmount итоговая стоимость
     * @param createdAt время создания
     * @param dueDate плановая дата готовности или {@code null}
     * @param itemCount сумма количества изделий
     * @param overdue признак просрочки
     */
    public record Entry(Long id, String orderNumber, Person client, Person employee, OrderStatus status,
                        BigDecimal totalAmount, Instant createdAt, LocalDate dueDate, int itemCount, boolean overdue) {}
    /**
     * Позиция в карточке заказа. Название, цена и срок взяты из сохранённого снимка услуги.
     * @param id идентификатор позиции
     * @param serviceId идентификатор услуги в каталоге
     * @param serviceName название при добавлении
     * @param quantity число изделий
     * @param unitPrice цена за единицу при добавлении
     * @param durationDays нормативный срок при добавлении
     * @param itemDescription описание изделий
     * @param subtotal стоимость позиции
     */
    public record Item(Long id, Long serviceId, String serviceName, int quantity, BigDecimal unitPrice,
                       int durationDays, String itemDescription, BigDecimal subtotal) {}
    /**
     * Событие истории статусов для карточки заказа.
     * @param id идентификатор события
     * @param changedBy участник, выполнивший действие
     * @param oldStatus предыдущий статус или {@code null} при создании
     * @param newStatus статус после события
     * @param comment комментарий к переходу
     * @param changedAt время события
     */
    public record History(Long id, Person changedBy, OrderStatus oldStatus, OrderStatus newStatus,
                          String comment, Instant changedAt) {}
    /**
     * Карточка заказа с составом, историей и подсказками по доступным действиям.
     * @param summary основные реквизиты заказа
     * @param comment комментарий к заказу
     * @param acceptedAt время принятия
     * @param readyAt фактическое время готовности
     * @param completedAt время выдачи
     * @param estimatedDays максимальный нормативный срок среди позиций
     * @param suggestedDueDate предложенная дата готовности
     * @param items сохранённые позиции
     * @param history события в хронологическом порядке
     * @param availableStatuses переходы, доступные текущему пользователю
     * @param editable доступность редактирования
     * @param deletable доступность удаления
     */
    public record Detail(Entry summary, String comment, Instant acceptedAt, Instant readyAt, Instant completedAt,
                         int estimatedDays, LocalDate suggestedDueDate, List<Item> items, List<History> history,
                         List<OrderStatus> availableStatuses, boolean editable, boolean deletable) {}
}
