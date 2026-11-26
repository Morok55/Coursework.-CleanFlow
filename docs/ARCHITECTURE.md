# Архитектура

CleanFlow использует React SPA, модульный монолит Spring Boot и PostgreSQL. Браузер получает React и обращается к `/api` через тот же origin. В Docker проксирование выполняет Nginx, в режиме разработки — Vite.

```mermaid
flowchart LR
  React["React · маршруты, формы и диаграммы"] -->|JSON / REST| Proxy["Nginx или Vite"]
  Proxy --> Security["Spring Security · сессии и CSRF"]
  Security --> Controllers["REST-контроллеры · DTO"]
  Controllers --> Services["Сервисы · транзакции и проверки"]
  Services --> JPA["Spring Data JPA / Hibernate"]
  Services --> Stats["JdbcClient · агрегаты"]
  JPA --> Pg[("PostgreSQL")]
  Stats --> Pg
  Flyway --> Pg
```

Контроллеры валидируют DTO и проверяют роли. Сервисы проверяют принадлежность заказа, применяют правила предметной области и собирают DTO внутри транзакции. JPA использует ленивые связи и пакетную загрузку, Open Session in View выключен. Поиск по связанным позициям использует `exists`, чтобы заказ появлялся в списке один раз.

Статистика выполняется SQL-агрегатами PostgreSQL и читается в транзакции с `REPEATABLE READ`. В режиме Compose именованный том сохраняет данные независимо от контейнера.

## Вход и восстановление сессии

```mermaid
sequenceDiagram
  participant B as Браузер
  participant S as Spring Security и AuthController
  participant P as PostgreSQL
  B->>S: GET /api/auth/csrf
  S-->>B: CSRF-токен и cookie сессии
  B->>S: POST /api/auth/login с заголовком CSRF
  S->>P: Поиск аккаунта по нормализованному email
  P-->>S: Аккаунт, роль, BCrypt-хеш
  S->>S: Проверка пароля и активности, смена ID сессии
  S-->>B: DTO пользователя и новая HttpOnly cookie
  B->>S: GET /api/auth/me с cookie
  S->>P: Проверка активности, роли и версии доступа
  S-->>B: Текущий профиль или 401
```

Axios получает новый CSRF-токен после входа и выхода, а после ответа с кодом `CSRF` перечитывает токен и повторяет запрос один раз. Cookie сессии имеет `HttpOnly` и `SameSite=Lax`. Версия доступа привязана к времени изменения учётной записи. Изменение роли, блокировка и удаление прерывают старую сессию при следующем запросе. Обновление своего профиля или пароля продлевает текущую сессию с новой версией. Данные аутентификации живут в памяти браузера и на сервере.
