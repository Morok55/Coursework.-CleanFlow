# CleanFlow — информационно-справочная система химчистки

Курсовой проект по дисциплине «Современные технологии программирования» Финансового университета при Правительстве Российской Федерации.

Клиент просматривает каталог, оформляет заявки с несколькими позициями и отслеживает их готовность. Сотрудник принимает заказы, уточняет состав и срок, ведёт их до выдачи и анализирует статистику. Администратор дополнительно управляет справочниками, аккаунтами и ролями. Данные сохраняются в PostgreSQL.

## Стек

| Часть | Технологии |
| --- | --- |
| Сервер | Java 21, Spring Boot 3.5.7, Spring Web, Spring Security, Spring Data JPA, Hibernate, Jakarta Bean Validation, BCrypt, Flyway |
| Интерфейс | JavaScript, React 18.3.1, Vite 6.3.5, React Router 6.30.1, Axios 1.11.0, Tailwind CSS 3.4.17, Lucide React 0.468.0, Recharts 2.15.4 |
| Инфраструктура | PostgreSQL 16 с ICU, Maven Wrapper 3.3.4 с Maven 3.9.16, Docker Compose, Nginx 1.28 |
| Тестирование | JUnit 5, Spring Boot Test, Testcontainers, Playwright для браузерного сценария |

## Запуск через Docker Compose

Установите Docker Desktop с Docker Compose v2 на Windows/macOS или Docker Engine с плагином Compose на Linux. Запустите Docker и откройте терминал в корне проекта. Отдельная установка Java и Node.js для этого способа не требуется.

В PowerShell:

```powershell
Copy-Item .env.example .env
docker compose up --build
```

В Bash:

```bash
cp .env.example .env
docker compose up --build
```

Откройте **http://localhost:8088**. При первом запуске Docker скачивает базовые образы и зависимости. Compose ожидает готовности БД перед запуском сервера. Сервер подключается к PostgreSQL по внутренней сети Compose. Spring применяет миграции и заполняет демонстрационные данные, если включён `APP_DEMO=true`. При повторном запуске существующая база сохраняется. После первой сборки стек можно запускать командой `docker compose up --no-build` из локальных образов.

| Роль | Электронная почта | Пароль |
| --- | --- | --- |
| Администратор | `admin@cleanflow.test` | `Admin123!` |
| Сотрудник | `employee@cleanflow.test` | `Employee123!` |
| Второй сотрудник | `employee2@cleanflow.test` | `Employee123!` |
| Клиент | `client@cleanflow.test` | `Client123!` |

Учётные записи и пароль PostgreSQL из примера предназначены для локальной демонстрации. При `APP_DEMO=false` на пустой базе доступны регистрация и вход клиента. Для локальной недемонстрационной установки назначьте первую роль `ADMIN` оператором базы после регистрации нужной учётной записи, например в `psql` обновлением `users.role` по её точному email.

## Режим разработки

Установите JDK 21 и Node.js 22 с npm. Укажите путь к JDK в `JAVA_HOME` и убедитесь, что `java -version` и `node --version` выполняются. Maven Wrapper загрузит заданную версию Maven при первом вызове. Сначала запустите PostgreSQL:

```text
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d db
```

Если PostgreSQL уже установлен, создайте отдельную базу `cleanflow` и роль, владеющую этой базой. Поддерживаются PostgreSQL с ICU и версией 16 или совместимой более новой.

В первом терминале PowerShell:

```powershell
$env:APP_DEMO = 'true'
Set-Location backend
.\mvnw.cmd spring-boot:run
```

В Bash:

```bash
cd backend
APP_DEMO=true sh ./mvnw spring-boot:run
```

Файл `docker-compose.dev.yml` открывает доступ к PostgreSQL с компьютера для запуска backend из Maven. По умолчанию сервер подключается к `jdbc:postgresql://localhost:15432/cleanflow` как `cleanflow` с паролем `cleanflow_dev`. При использовании установленного PostgreSQL на порту 5432, другом порту или с другими реквизитами задайте `DB_URL`, `DB_USER` и `DB_PASSWORD` вручную. Compose читает корневой `.env` сам, процессы Maven и Vite используют переменные терминала.

Во втором терминале:

```text
cd frontend
npm ci
npm run dev
```

На Windows при ограничении запуска PowerShell-скриптов используйте `npm.cmd`. Интерфейс доступен по **http://localhost:5173**, а прокси Vite направляет `/api` на **http://127.0.0.1:8081**. При смене `SERVER_PORT` задайте для Vite `API_PROXY_TARGET`, например `http://127.0.0.1:8181`. После установки зависимостей приложение запускается без внешних API, CDN и шрифтов.

## Структура и документация

- `backend/` — REST API, хранение и бизнес-логика Spring Boot.
- `frontend/` — русскоязычный интерфейс React и конфигурация Nginx.
- `tests/browser_smoke.py` — сквозной сценарий Playwright.
- [Архитектура](docs/ARCHITECTURE.md), [база данных](docs/DATABASE.md), [API](docs/API.md), [бизнес-логика](docs/BUSINESS_LOGIC.md), [проверки](docs/TESTING.md), [структура исходников](docs/PROJECT_STRUCTURE.md).

ФИО автора, учебная группа и контакты настраиваются в [authorConfig.js](frontend/src/config/authorConfig.js). В режиме разработки изменения появятся после обновления страницы. Для контейнерного интерфейса пересоберите его командой `docker compose up -d --build frontend`.

## Тесты, покрытие и JavaDoc

Серверные тесты используют Java 21. Для интеграционных сценариев запустите Docker. Testcontainers создаст отдельный PostgreSQL 16. В каталоге `backend` выполните:

```powershell
.\mvnw.cmd clean test
.\mvnw.cmd javadoc:javadoc javadoc:test-javadoc
```

В Bash используйте `sh ./mvnw` вместо `.\mvnw.cmd`. Команда `test` запускает модульные и интеграционные тесты и автоматически формирует отчёты JaCoCo в `backend/target/site/jacoco/`. Откройте `index.html` для просмотра или `jacoco.xml` для обработки инструментами. Для сборки JAR выполните `.\mvnw.cmd clean package`. JavaDoc включает приватные элементы. Главные страницы документации исходников и тестов находятся в `backend/target/reports/apidocs/index.html` и `backend/target/reports/testapidocs/index.html`.

В каталоге `frontend` выполните:

```text
npm ci
npm run test:coverage
npm run build
```

`npm test` запускает Vitest. Команда `npm run test:coverage` формирует HTML в `frontend/coverage/index.html`, сводку `coverage-summary.json` и XML `cobertura-coverage.xml` в том же каталоге. Настройка отдельной тестовой базы и запуск Playwright описаны в [TESTING.md](docs/TESTING.md).

## Остановка приложения

- Проверка Compose: `docker compose config --quiet`.
- Остановка Compose: `docker compose down`. Команда сохраняет том базы. В режиме разработки завершите Vite и Maven через Ctrl+C, затем остановите БД командой `docker compose stop db`.

### Сброс демонстрационной базы

**`docker compose down -v` удаляет весь том PostgreSQL**, включая любую введённую вами информацию. Выполняйте её только для осознанного сброса отдельной демонстрационной базы. После следующего запуска с `APP_DEMO=true` Flyway и демонстрационный инициализатор заполнят новую БД.

## Частые проблемы

| Проблема | Что проверить |
| --- | --- |
| Docker не отвечает | Запустите Docker Desktop или Docker Engine и проверьте `docker version` |
| PostgreSQL не запускается в режиме разработки из-за занятого или зарезервированного порта | Укажите свободный `DB_PORT` в `.env` и тот же порт в `DB_URL` для Maven. В Windows зарезервированные порты показывает `netsh interface ipv4 show excludedportrange protocol=tcp` |
| Порт 8088 занят | Измените `WEB_PORT` в `.env` и откройте новый порт |
| На входе 502 или сервер недоступен | Проверьте `docker compose logs backend db` либо вывод Maven. Дождитесь запуска сервера и миграций |
| Демонстрационные данные отсутствуют | Проверьте `APP_DEMO=true` и настройки подключения к нужной базе. Инициализатор запускается однократно для базы |
| Ошибка подключения после смены пароля в `.env` | PostgreSQL применяет переменные создания роли при первом запуске тома. Обновите пароль существующей роли или верните исходное значение |
| Browser не найден при запуске теста | Выполните `python -m playwright install chromium` |
