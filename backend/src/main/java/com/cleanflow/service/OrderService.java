package com.cleanflow.service;

import com.cleanflow.dto.OrderDto.*;
import com.cleanflow.dto.PageResult;
import com.cleanflow.entity.*;
import com.cleanflow.enums.*;
import com.cleanflow.exception.ApiException;
import com.cleanflow.repository.*;
import com.cleanflow.security.SessionUser;
import com.cleanflow.specification.OrderSpecification;
import static com.cleanflow.specification.QuerySupport.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.lang.NonNull;
import org.springframework.transaction.annotation.Transactional;

/** Собирает заказ и управляет его жизненным циклом. Изменение заказа, позиций и истории выполняется в одной транзакции. */
@Service
@Transactional(readOnly = true)
public class OrderService {
    /** Разрешённые поля сортировки заказов. */
    private static final Set<String> SORT = Set.of("createdAt", "totalAmount", "orderNumber", "dueDate");
    /** Хранит заказы и блокирует их при изменении. */
    private final OrderRepository orders;
    /** Загружает владельца и участников переходов. */
    private final UserRepository users;
    /** Предоставляет текущие цены и нормативы новых позиций. */
    private final CleaningServiceRepository services;

    /**
     * Подключает заказы, аккаунты и каталог.
     * @param orders хранилище заказов
     * @param users хранилище участников заказа
     * @param services каталог услуг
     */
    public OrderService(OrderRepository orders, UserRepository users, CleaningServiceRepository services) {
        this.orders = orders;
        this.users = users;
        this.services = services;
    }

    /**
     * Возвращает доступные заказы. Для клиента выборка всегда ограничена его собственной учётной записью.
     *
     * @param actor текущий пользователь
     * @param query фильтры, сортировка и параметры страницы
     * @param clientId фильтр по клиенту для персонала или {@code null}
     * @return страница заказов
     * @see OrderSpecification
     */
    public PageResult<Entry> search(SessionUser actor, OrdersQuery query, Long clientId) {
        Long visibleClient = actor.staff() ? clientId : actor.id();
        return PageResult.of(orders.findAll(OrderSpecification.filter(query, visibleClient, actor.staff()),
                page(query.page(), query.size(), query.sort(), query.direction(), SORT, "createdAt")).map(this::entry));
    }

    /**
     * Возвращает карточку заказа вместе с доступными действиями.
     *
     * @param actor текущий пользователь
     * @param id идентификатор заказа
     * @return карточка с позициями и историей
     * @throws ApiException если заказ отсутствует или принадлежит другому клиенту
     */
    public Detail detail(SessionUser actor, Long id) {
        return view(find(actor, id, false), actor);
    }

    /**
     * Создаёт заявку с актуальными ценами и первой записью истории. Клиент определяется по сессии, а персонал выбирает действующего клиента.
     *
     * @param actor пользователь, оформляющий заявку
     * @param input состав заявки и клиент, если его выбирает персонал
     * @return сохранённая заявка в статусе {@link OrderStatus#NEW}
     * @throws ApiException если клиент или услуга недоступны либо у новой позиции указан идентификатор
     */
    @Transactional
    public Detail create(SessionUser actor, Write input) {
        Long clientId = actor.staff() ? input.clientId() : actor.id();
        if (clientId == null) throw ApiException.invalid("Выберите клиента");
        var client = users.findById(clientId)
                .filter(u -> u.role == Role.CLIENT && u.enabled)
                .orElseThrow(() -> ApiException.invalid("Выберите действующую учётную запись клиента"));
        if (input.items().stream().anyMatch(item -> item.id() != null)) {
            throw ApiException.invalid("У новой позиции отсутствует идентификатор");
        }
        var order = new Order();
        order.orderNumber = String.format(Locale.ROOT, "CF-%06d", orders.nextNumber());
        order.client = client;
        order.status = OrderStatus.NEW;
        order.comment = input.comment();
        order.createdAt = Instant.now();
        updateItems(order, input.items());
        record(order, null, actor.id(), null, order.createdAt);
        return view(orders.saveAndFlush(order), actor);
    }

    /**
     * Меняет состав и комментарий до начала обработки. У принятого заказа можно изменить срок. Существующие позиции сохраняют прежние цены.
     *
     * @param actor сотрудник или администратор
     * @param id идентификатор заказа
     * @param input полный состав, комментарий и необязательный срок
     * @return обновлённая карточка
     * @throws ApiException если заказ недоступен, редактирование запрещено или данные некорректны
     */
    @Transactional
    public Detail update(SessionUser actor, Long id, Write input) {
        var order = find(actor, id, true);
        if (!actor.staff()) throw ApiException.forbidden("Редактировать заказ может только сотрудник");
        if (!order.status.editable()) throw ApiException.conflict("Состав можно изменить только до начала обработки");
        updateItems(order, input.items());
        order.comment = input.comment();
        order.updatedAt = Instant.now();
        if (input.dueDate() != null) {
            if (order.acceptedAt == null) throw ApiException.invalid("Срок готовности назначается при принятии заявки");
            checkDueDate(input.dueDate(), order.acceptedAt);
            order.dueDate = input.dueDate();
        }
        return view(orders.saveAndFlush(order), actor);
    }

    /**
     * Применяет разрешённый переход и записывает его в историю. При принятии назначает ответственного и срок, при готовности и выдаче фиксирует фактическое время.
     *
     * @param actor участник перехода, указанный в истории
     * @param id идентификатор заказа
     * @param input новый статус, комментарий и необязательный срок при принятии
     * @return карточка после перехода
     * @throws ApiException если заказ недоступен, переход запрещён или срок некорректен
     * @see OrderStatus#next()
     */
    @Transactional
    public Detail changeStatus(SessionUser actor, Long id, StatusChange input) {
        var order = find(actor, id, true);
        if (!actor.staff() && (order.status != OrderStatus.NEW || input.status() != OrderStatus.CANCELLED)) {
            throw ApiException.forbidden("Можно отменить только новую заявку");
        }
        if (!order.status.next().contains(input.status())) throw ApiException.conflict("Этот переход статуса недоступен");
        if (input.dueDate() != null && input.status() != OrderStatus.ACCEPTED) {
            throw ApiException.invalid("В запросе статуса срок указывается только при принятии");
        }
        var previous = order.status;
        Instant now = Instant.now();
        switch (input.status()) {
            case ACCEPTED -> {
                LocalDate due = input.dueDate() == null ? suggested(order) : input.dueDate();
                checkDueDate(due, now);
                order.employee = users.findById(actor.id()).orElseThrow();
                order.acceptedAt = now;
                order.dueDate = due;
            }
            case READY -> order.readyAt = now;
            case COMPLETED -> order.completedAt = now;
            default -> { }
        }
        order.status = input.status();
        record(order, previous, actor.id(), input.comment(), now);
        return view(orders.saveAndFlush(order), actor);
    }

    /**
     * Удаляет новую или отменённую заявку вместе с её позициями и историей.
     *
     * @param actor администратор
     * @param id идентификатор заявки
     * @throws ApiException если заказ недоступен либо роль или статус не позволяют удалить заявку
     */
    @Transactional
    public void delete(SessionUser actor, Long id) {
        var order = find(actor, id, true);
        if (actor.role() != Role.ADMIN) throw ApiException.forbidden("Удалять заказы может только администратор");
        if (!deletable(order)) throw ApiException.conflict("Удалить можно только новую или отменённую заявку");
        orders.delete(order);
        orders.flush();
    }

    /**
     * Читает историю в хронологическом порядке с той же проверкой доступа, что и для карточки заказа.
     *
     * @param actor текущий пользователь
     * @param id идентификатор заказа
     * @return события от создания заявки до текущего статуса
     * @throws ApiException если заказ отсутствует или принадлежит другому клиенту
     */
    public List<History> history(SessionUser actor, Long id) {
        return history(find(actor, id, false));
    }

    /**
     * Загружает заказ и проверяет владельца. Для записи удерживает блокировку строки до конца транзакции.
     * @param actor текущий пользователь
     * @param id ключ заказа
     * @param lock нужна ли блокировка для записи
     * @return доступный заказ
     * @throws ApiException если заказ отсутствует или принадлежит другому клиенту
     */
    @NonNull
    private Order find(SessionUser actor, long id, boolean lock) {
        var order = (lock ? orders.findForUpdate(id) : orders.findById(id)).orElse(null);
        if (order == null) throw ApiException.missing("Заказ не найден");
        if (!actor.staff() && !actor.id().equals(order.client.getId())) {
            throw ApiException.forbidden("У вас нет доступа к этому заказу");
        }
        return order;
    }

    /**
     * Сохраняет снимки существующих позиций, добавляет новые по каталогу и пересчитывает сумму. Изъятые позиции удаляет Hibernate.
     * @param order изменяемый заказ
     * @param inputs состав после сохранения
     * @throws ApiException если услуга недоступна либо сохранённую позицию нельзя сопоставить
     */
    private void updateItems(Order order, List<ItemInput> inputs) {
        var existing = order.items.stream().collect(Collectors.toMap(item -> item.id, Function.identity()));
        for (var input : inputs) {
            OrderItem item;
            if (input.id() == null) {
                var service = services.findById(Objects.requireNonNull(input.serviceId())).filter(value -> value.isActive())
                        .orElseThrow(() -> ApiException.invalid("Одна из выбранных услуг больше недоступна"));
                item = new OrderItem();
                item.order = order;
                item.service = service;
                // Геттеры читают значения и у загруженной услуги, и у ленивого прокси Hibernate.
                item.serviceName = service.getName();
                item.unitPrice = service.getPrice();
                item.durationDays = service.getDurationDays();
                order.items.add(item);
            } else {
                item = existing.remove(input.id());
                if (item == null || !item.service.getId().equals(input.serviceId())) {
                    throw ApiException.invalid("Позиция заказа не найдена или изменена. Добавьте новую позицию");
                }
            }
            item.quantity = input.quantity();
            item.itemDescription = input.itemDescription();
        }
        order.items.removeAll(existing.values());
        // BigDecimal сохраняет точность десятичных цен при умножении и суммировании.
        order.totalAmount = order.items.stream().map(item -> item.subtotal())
                .reduce(BigDecimal.ZERO, (total, subtotal) -> total.add(subtotal));
    }

    /**
     * Добавляет событие к истории заказа.
     * @param order заказ
     * @param from предыдущий статус, отсутствующий у первой записи
     * @param actor идентификатор участника
     * @param comment комментарий к переходу
     * @param now время события
     */
    private void record(Order order, OrderStatus from, long actor, String comment, Instant now) {
        var event = new OrderStatusHistory();
        event.order = order;
        event.changedBy = users.getReferenceById(actor);
        event.oldStatus = from;
        event.newStatus = order.status;
        event.comment = comment;
        event.changedAt = now;
        order.history.add(event);
    }

    /**
     * Проверяет, что плановая дата не предшествует дню принятия по Москве.
     * @param due плановая дата
     * @param accepted время принятия
     * @throws ApiException если срок раньше дня принятия
     */
    private void checkDueDate(LocalDate due, Instant accepted) {
        if (due.isBefore(date(accepted))) throw ApiException.invalid("Дата готовности не может быть раньше даты принятия");
    }

    /**
     * Находит максимальный норматив среди сохранённых позиций.
     * @param order заказ
     * @return длительность в календарных днях или ноль для пустого состава
     */
    private int estimatedDays(Order order) {
        return order.items.stream().mapToInt(item -> item.durationDays).max().orElse(0);
    }

    /**
     * Складывает норматив и день принятия по Москве. Для новой заявки отсчитывает от сегодняшней даты.
     * @param order заказ
     * @return предлагаемая дата готовности
     */
    private LocalDate suggested(Order order) {
        var base = order.acceptedAt == null ? today() : date(order.acceptedAt);
        return base.plusDays(estimatedDays(order));
    }

    /**
     * Проверяет, допускает ли статус удаление заявки.
     * @param order заказ
     * @return признак новой или отменённой заявки
     */
    private boolean deletable(Order order) {
        return order.status == OrderStatus.NEW || order.status == OrderStatus.CANCELLED;
    }

    /**
     * Проецирует данные участника на краткое представление.
     * @param user участник или {@code null}, если он не назначен
     * @return идентификатор и имя либо {@code null}
     */
    private Person person(User user) {
        return user == null ? null : new Person(user.getId(), user.getFullName());
    }

    /**
     * Готовит строку таблицы с количеством изделий и признаком просрочки.
     * @param order заказ
     * @return представление для списков
     */
    private Entry entry(Order order) {
        boolean pending = order.status == OrderStatus.ACCEPTED || order.status == OrderStatus.IN_PROGRESS;
        boolean overdue = pending && order.dueDate != null && order.dueDate.isBefore(today());
        return new Entry(order.id, order.orderNumber, person(order.client), person(order.employee), order.status,
                order.totalAmount, order.createdAt, order.dueDate, order.items.stream().mapToInt(item -> item.quantity).sum(), overdue);
    }

    /**
     * Преобразует уже упорядоченную историю из сущности в DTO.
     * @param order заказ
     * @return список событий
     */
    private List<History> history(Order order) {
        return order.history.stream().map(event -> new History(event.id, person(event.changedBy), event.oldStatus,
                event.newStatus, event.comment, event.changedAt)).toList();
    }

    /**
     * Собирает карточку и доступные действия для роли и статуса.
     * @param order заказ
     * @param actor текущий пользователь
     * @return карточка заказа
     */
    private Detail view(Order order, SessionUser actor) {
        var items = order.items.stream().map(item -> new Item(item.id, item.service.getId(), item.serviceName, item.quantity,
                item.unitPrice, item.durationDays, item.itemDescription, item.subtotal())).toList();
        var next = actor.staff() ? order.status.next() :
                order.status == OrderStatus.NEW ? List.of(OrderStatus.CANCELLED) : List.<OrderStatus>of();
        return new Detail(entry(order), order.comment, order.acceptedAt, order.readyAt, order.completedAt,
                estimatedDays(order), suggested(order), items, history(order), next,
                actor.staff() && order.status.editable(), actor.role() == Role.ADMIN && deletable(order));
    }
}
