# База данных

Схема создаётся миграциями Flyway в `backend/src/main/resources/db/migration/`. Шесть предметных таблиц используют первичные ключи `bigint`, ограничения и внешние ключи. Даты событий хранятся как `timestamptz`, плановый срок — как `date`. Для регистронезависимого поиска кириллицы текстовые поля используют детерминированную ICU-локаль `und-x-icu`.

| Таблица | Поля и ограничения |
| --- | --- |
| `users` | `id`, `full_name`, `email` (уникальный, в нижнем регистре), `phone`, `password_hash`, `role` (CLIENT, EMPLOYEE, ADMIN), `enabled`, `created_at`, `updated_at` |
| `categories` | `id`, `name` (уникальность с учётом регистронезависимого сравнения), `description`, `created_at`, `updated_at` |
| `services` | `id`, `category_id`, `name`, `description`, `price numeric(12,2)` (больше нуля), `duration_days` (больше нуля), `active`, `created_at`, `updated_at` |
| `orders` | `id`, `order_number` (уникален), `client_id`, `employee_id` (может быть NULL), `status`, `total_amount numeric(18,2)`, `comment`, `created_at`, `accepted_at`, `due_date`, `ready_at`, `completed_at`, `updated_at` |
| `order_items` | `id`, `order_id`, `service_id`, `service_name` (снимок), `quantity` (1–999), `unit_price numeric(12,2)` (снимок), `duration_days` (снимок), `item_description` |
| `order_status_history` | `id`, `order_id`, `changed_by`, `old_status` (NULL при создании), `new_status`, `comment`, `changed_at` |
| `demo_state` | Служебная отметка однократного заполнения. `id=1`, `seeded_at` |

```mermaid
erDiagram
  USERS ||--o{ ORDERS : client_id
  USERS o|--o{ ORDERS : employee_id
  USERS ||--o{ ORDER_STATUS_HISTORY : changed_by
  CATEGORIES ||--o{ SERVICES : category_id
  ORDERS ||--|{ ORDER_ITEMS : contains
  SERVICES ||--o{ ORDER_ITEMS : service_id
  ORDERS ||--|{ ORDER_STATUS_HISTORY : records
```

Индексы покрывают идентификаторы клиентских заказов, ответственного сотрудника, дату оформления, статус и срок, категорию и ссылки позиций и истории. Номер заказа формируется из последовательности `order_number_seq`. При отмене транзакции возможны пропуски номеров. Уникальность не зависит от параллельных запросов.

Внешние ключи защищают используемые услуги, категории и пользователей. Каскадное удаление заказа затрагивает позиции и историю. Минимальный размер заказа проверяется DTO и бизнес-операцией. Инициализация demo создаёт 18 пользователей, 5 категорий, 20 услуг и 60 заказов. Отметка и данные сохраняются одной транзакцией, поэтому после ошибки заполнение можно безопасно повторить.
