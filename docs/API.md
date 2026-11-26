# REST API

Базовый путь `/api`. Запросы и ответы с телом используют JSON. Идентификаторы числовые, денежные значения передаются в рублях, даты — в ISO 8601. Для изменяющих запросов нужен заголовок с CSRF-токеном из `GET /api/auth/csrf`. Используйте ту же cookie после получения токена. После входа токен нужно запросить заново.

Обозначения прав. **Все** — авторизованные пользователи. **Персонал** — сотрудник и администратор. **Клиент** видит только свои заказы.

| Метод и путь | Права | Ответ и назначение |
| --- | --- | --- |
| `GET /auth/csrf` | Публичный | 200, `{headerName, parameterName, token}` |
| `POST /auth/register` | Публичный | 201, аккаунт CLIENT. Тело `fullName, email, phone, password` |
| `POST /auth/login` | Публичный | 200, аккаунт. Тело `email, password` |
| `POST /auth/logout` | Все | 204, завершение сессии |
| `GET /auth/me`, `GET /profile` | Все | 200, текущий аккаунт |
| `PUT /profile` | Все | 200, аккаунт. Тело `fullName, email, phone` |
| `PUT /profile/password` | Все | 204. Тело `currentPassword, newPassword` |
| `GET /categories`, `GET /categories/{id}` | Все | 200, страница категорий или категория |
| `POST /categories`, `PUT /categories/{id}` | Администратор | 201/200, категория. Тело `name, description` |
| `DELETE /categories/{id}` | Администратор | 204, удаление категории без услуг |
| `GET /services`, `GET /services/{id}` | Все | 200, страница услуг или услуга. Неактивные услуги доступны администратору |
| `POST /services`, `PUT /services/{id}` | Администратор | 201/200, услуга. Тело `categoryId, name, description, price, durationDays, active` |
| `PATCH /services/{id}/active` | Администратор | 200, услуга. Тело `{active}` |
| `DELETE /services/{id}` | Администратор | 204, удаление неиспользуемой услуги |
| `GET /orders`, `GET /orders/{id}` | Все | 200, страница заказов или карточка |
| `POST /orders` | Все | 201, карточка новой заявки |
| `PUT /orders/{id}` | Персонал | 200, карточка после редактирования |
| `PATCH /orders/{id}/status` | Все | 200, карточка после перехода. Тело `status, dueDate, comment`. Клиент может отменить свою новую заявку |
| `GET /orders/{id}/history` | Все | 200, события в хронологическом порядке |
| `DELETE /orders/{id}` | Администратор | 204, удаление новой или отменённой заявки |
| `GET /clients`, `GET /clients/{id}` | Персонал | 200, страница клиентов или клиент с количеством заказов |
| `GET /clients/{id}/orders` | Персонал | 200, страница заказов клиента |
| `GET /employees` | Персонал | 200, список персонала для фильтра, элементы `id, fullName` |
| `GET /users`, `GET /users/{id}` | Администратор | 200, страница аккаунтов или аккаунт |
| `PATCH /users/{id}/role` | Администратор | 200, аккаунт. Тело `{role}` |
| `PATCH /users/{id}/enabled` | Администратор | 200, аккаунт. Тело `{enabled}` |
| `DELETE /users/{id}` | Администратор | 204, удаление несвязанного аккаунта |
| `GET /dashboard` | Все | 200, `totals, statuses, daily, recent, upcoming`, область зависит от роли |
| `GET /statistics` | Персонал | 200, `users, clients, from, to, totals, statuses, daily, popular` |

## Списки

Общие параметры `q` для поиска, `page` (с нуля), `size` (10, 20 или 50), `sort`, `direction` (`asc` или `desc`). Формат страницы содержит `content, page, size, totalElements, totalPages`. Пустой результат возвращает пустой массив `content`.

| Список | Дополнительные фильтры | Поля сортировки |
| --- | --- | --- |
| Категории | Поиск по названию и описанию | `name` |
| Услуги | `categoryId, minPrice, maxPrice, maxDays, active` | `name, price, durationDays` |
| Заказы | `status, from, to, minPrice, maxPrice, dueFrom, dueTo, employeeId` | `createdAt, totalAmount, orderNumber, dueDate` |
| Пользователи | `role, enabled` | `fullName, email, createdAt` |
| Клиенты | `enabled` | `fullName, email, createdAt` |

В заказах поиск проверяет номер и названия услуг из снимков, а для персонала ещё ФИО клиента. Фильтр `employeeId` действует для персонала. Параметры `from/to` фильтруют дату оформления, `dueFrom/dueTo` — плановую дату готовности. Пользователи и клиенты ищутся по ФИО, email и телефону. Услуги ищутся по названию и описанию. Даты указываются как `ГГГГ-ММ-ДД`.

Для `/statistics` параметр `period` принимает `WEEK`, `MONTH_30` (по умолчанию), `MONTH`, `ALL` или `CUSTOM`. Для `CUSTOM` обязательны `from` и `to`. Элементы `statuses` имеют поля `status,value`, `daily` — `day,value`, `popular` — `name,value`.

## DTO

- **Account** содержит `id, fullName, email, phone, role, enabled, createdAt`. **Client** содержит `account, orderCount`.
- **CategoryView** содержит `id, name, description, serviceCount`. **ServiceView** содержит `id, categoryId, categoryName, name, description, price, durationDays, active`.
- **OrderWrite** содержит `clientId, items, comment, dueDate`. `clientId` выбирает персонал при создании. Каждый элемент `items` содержит `serviceId, quantity, itemDescription` и необязательный `id` существующей позиции при редактировании. `dueDate` в этой форме относится к уже принятому заказу.
- **OrderEntry** содержит `id, orderNumber, client, employee, status, totalAmount, createdAt, dueDate, itemCount, overdue`. Представление `Person` содержит `id, fullName`.
- **OrderDetail** содержит `summary, comment, acceptedAt, readyAt, completedAt, estimatedDays, suggestedDueDate, items, history, availableStatuses, editable, deletable`. Позиции возвращают снимки `serviceName, unitPrice, durationDays`, а также `id, serviceId, quantity, itemDescription, subtotal`. История содержит `id, changedBy, oldStatus, newStatus, comment, changedAt`.
- **Totals** содержит `totalOrders, overdue, averageHours, sumCompleted, averageCompleted, minCompleted, maxCompleted`.

## Ошибки

```json
{
  "code": "VALIDATION",
  "message": "Проверьте заполнение полей",
  "timestamp": "2026-01-01T09:00:00Z",
  "fieldErrors": {"email": "Укажите действительный email"}
}
```

| Статус | Значение |
| --- | --- |
| 400 | Нарушение валидации, неверный формат или диапазон |
| 401 | Нет сессии либо не удалось войти |
| 403 | Недостаточные права или недействительный CSRF-токен |
| 404 | Запись или маршрут отсутствует |
| 409 | Дубликат, связь с другой записью, конфликт с текущим статусом |
| 500 | Неожиданная ошибка сервера |
| 503 | База временно недоступна |
