# Структура исходников

| Путь | Назначение |
| --- | --- |
| `backend/src/main/java/com/cleanflow/controller` | HTTP-маршруты. `AuthController`, `AccountController`, `CatalogController`, `OrderController`, `StatisticsController` |
| `…/service` | `AccountService` для аккаунтов, `CatalogService` для справочника, `OrderService` для заказа, `StatisticsService` для отчётов |
| `…/entity`, `…/enums` | JPA-сущности, роли и разрешённые переходы заказа |
| `…/dto` | Контракты входных и выходных данных, общий ответ пагинации |
| `…/repository`, `…/specification` | JPA-репозитории, агрегаты JdbcClient, комбинированные фильтры и сортировка |
| `…/security`, `…/config` | Версия учётной записи в сессии, конфигурация безопасности и demo-инициализатор |
| `…/exception` | Бизнес-исключения и единые ответы API |
| `backend/src/main/resources` | Настройки Spring, миграции, SQL демонстрационного наполнения |
| `backend/src/test` | Интеграционные сценарии MockMvc и PostgreSQL |
| `frontend/src/api`, `frontend/src/context` | HTTP-запросы Axios, CSRF, состояние входа и уведомления |
| `frontend/src/layouts`, `frontend/src/components` | Общий макет, навигация, ограничения маршрутов, таблицы, формы и графики |
| `frontend/src/pages`, `frontend/src/hooks` | Экраны, загрузка и фильтрация, отправка форм |
| `frontend/src/config`, `frontend/src/utils` | Данные автора, русские подписи, даты и деньги |
| `frontend/src/styles.css` | Tailwind и стили приложения с адаптивным макетом |
| `frontend/nginx.conf`, `docker-compose.yml` | Единый origin, маршрутизация SPA, контейнеры и том PostgreSQL |
