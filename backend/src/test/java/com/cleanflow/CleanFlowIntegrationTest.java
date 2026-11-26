package com.cleanflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.lang.NonNull;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import static com.cleanflow.specification.QuerySupport.today;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Проверяет REST API вместе с PostgreSQL, включая ограничения доступа и сохранение истории заказа. */
@SpringBootTest(properties = "app.demo=true", useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
class CleanFlowIntegrationTest {
    /** Создаёт тестовый экземпляр, в который Spring внедряет MVC и доступ к БД. */
    CleanFlowIntegrationTest() {}

    /** Пароль аккаунтов, созданных в сценариях регистрации. */
    private static final String PASSWORD = "Valid123!";
    /** JDBC-адрес отдельной тестовой базы при запуске без Testcontainers. */
    private static final String EXTERNAL = System.getenv("CLEANFLOW_TEST_DB_URL");
    /** Тестовый PostgreSQL, который используется при отсутствии внешней базы. */
    private static PostgreSQLContainer<?> postgres;

    /** HTTP-интерфейс для проверки полного стека Spring MVC. */
    @Autowired MockMvc mvc;
    /** Кодирует тела запросов и читает JSON-ответы. */
    @Autowired ObjectMapper json;
    /** Проверяет фактически записанные данные в PostgreSQL. */
    @Autowired JdbcTemplate database;
    /** Проверяет, что записанный хеш соответствует исходному паролю. */
    @Autowired PasswordEncoder encoder;
    /** Цепочка безопасности для проверки отказа до контроллера. */
    @Autowired FilterChainProxy security;

    /**
     * Запускает PostgreSQL при необходимости и подставляет параметры подключения.
     * @param properties реестр свойств тестового Spring-контекста
     */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        if (EXTERNAL == null) {
            postgres = new PostgreSQLContainer<>("postgres:16");
            postgres.start();
        }
        properties.add("spring.datasource.url", CleanFlowIntegrationTest::databaseUrl);
        properties.add("spring.datasource.username", CleanFlowIntegrationTest::databaseUser);
        properties.add("spring.datasource.password", CleanFlowIntegrationTest::databasePassword);
    }

    /**
     * Выбирает URL контейнера или внешней БД.
     * @return JDBC-адрес тестовой базы
     */
    private static String databaseUrl() { return EXTERNAL == null ? postgres.getJdbcUrl() : EXTERNAL; }
    /**
     * Выбирает пользователя из тех же параметров, что и JDBC-адрес.
     * @return имя пользователя тестовой базы
     */
    private static String databaseUser() { return EXTERNAL == null ? postgres.getUsername() : System.getenv("CLEANFLOW_TEST_DB_USER"); }
    /**
     * Выбирает пароль для текущего тестового подключения.
     * @return пароль пользователя тестовой базы
     */
    private static String databasePassword() { return EXTERNAL == null ? postgres.getPassword() : System.getenv("CLEANFLOW_TEST_DB_PASSWORD"); }

    /**
     * Проверяет регистрацию, вход, профиль и смену пароля.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void registrationAuthorizationProfileAndPassword() throws Exception {
        String email = email();
        JsonNode profile = register(email);
        long userId = profile.path("id").asLong();
        assertThat(profile.path("role").asText()).isEqualTo("CLIENT");
        assertThat(profile.has("passwordHash")).isFalse();
        String hash = database.queryForObject("select password_hash from users where id=?", String.class, userId);
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(encoder.matches(PASSWORD, hash)).isTrue();
        var start = new MockHttpSession();
        write(start, post("/api/auth/register"), registration(email.toUpperCase()), 409);
        write(start, post("/api/auth/login"), Map.of("email", email, "password", "BadPass!"), 401);
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").session(start).contentType("application/json")
            .content(Objects.requireNonNull(json.writeValueAsString(registration(email()))))).andExpect(status().isForbidden());
        var client = login(email, PASSWORD);
        mvc.perform(get("/api/auth/me").session(client)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(userId));
        write(client, put("/api/profile"), Map.of("fullName", "Имя изменено", "phone", "89990000110", "email", email), 200);
        mvc.perform(get("/api/profile").session(client)).andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Имя изменено"));
        write(client, put("/api/profile/password"), Map.of("currentPassword", PASSWORD, "newPassword", "Better123!"), 204);
        mvc.perform(get("/api/auth/me").session(client)).andExpect(status().isOk());
        write(client, post("/api/auth/logout"), null, 204);
        login(email, "Better123!");
    }

    /**
     * Проверяет жизненный цикл, стоимость заказа, фильтры и отчёт.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void aggregateLifecycleAndCombinedFilters() throws Exception {
        var admin = login("admin@cleanflow.test", "Admin123!");
        var staff = login("employee@cleanflow.test", "Employee123!");
        String email = email();
        long owner = register(email).path("id").asLong();
        var client = login(email, PASSWORD);
        var other = login("client@cleanflow.test", "Client123!");
        long category = category(admin);
        long first = service(admin, category, "Альфа " + UUID.randomUUID(), 700, true);
        long second = service(admin, category, "Бета " + UUID.randomUUID(), 250, true);
        long inactive = service(admin, category, "Скрытая " + UUID.randomUUID(), 300, false);
        write(client, post("/api/orders"), Map.of("items", List.of(item(inactive, 1))), 400);
        write(client, post("/api/orders"), Map.of("items", List.of(item(first, -1))), 400);
        JsonNode detail = write(client, post("/api/orders"), Map.of("clientId", 1, "items",
                List.of(item(first, 2), item(second, 1)), "comment", "Два вида изделий"), 201);
        long order = detail.path("summary").path("id").asLong();
        String number = detail.path("summary").path("orderNumber").asText();
        String path = "/api/orders/" + order;
        assertThat(detail.path("summary").path("client").path("id").asLong()).isEqualTo(owner);
        assertThat(new BigDecimal(detail.path("summary").path("totalAmount").asText())).isEqualByComparingTo("1650.00");
        assertThat(detail.path("history").size()).isEqualTo(1);
        mvc.perform(get(path).session(other)).andExpect(status().isForbidden());
        mvc.perform(get(path + "/history").session(other)).andExpect(status().isForbidden());
        mvc.perform(get("/api/users").session(client)).andExpect(status().isForbidden());
        write(client, patch(path + "/status"), Map.of("status", "ACCEPTED"), 403);
        write(staff, patch(path + "/status"), Map.of("status", "READY"), 409);
        write(staff, patch(path + "/status"), Map.of("status", "ACCEPTED", "dueDate", today().minusDays(1).toString()), 400);
        write(staff, patch(path + "/status"), Map.of("status", "ACCEPTED", "dueDate", today().plusDays(4).toString()), 200);

        String serviceName = detail.path("items").get(0).path("serviceName").asText();
        write(admin, put("/api/services/" + first), serviceInput(category, serviceName + " новая цена", 1600, true), 200);
        long itemId = detail.path("items").get(0).path("id").asLong();
        JsonNode edited = write(staff, put(path), Map.of("items", List.of(
                Map.of("id", itemId, "serviceId", first, "quantity", 3), item(first, 1),
                item(second, 1), item(second, 1)), "dueDate", today().plusDays(3).toString()), 200);
        assertThat(edited.path("items").get(0).path("serviceName").asText()).isEqualTo(serviceName);
        assertThat(new BigDecimal(edited.path("summary").path("totalAmount").asText())).isEqualByComparingTo("4200");
        mvc.perform(get("/api/orders").session(staff).param("q", "Бета").param("status", "ACCEPTED")
                .param("from", today().toString()).param("to", today().toString()).param("minPrice", "4200")
                .param("maxPrice", "4200").param("sort", "totalAmount").param("size", "20"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].orderNumber").value(number));
        write(staff, patch(path + "/status"), Map.of("status", "IN_PROGRESS"), 200);
        write(staff, put(path), Map.of("items", List.of(item(first, 1))), 409);
        write(staff, patch(path + "/status"), Map.of("status", "READY"), 200);
        mvc.perform(get(path + "/history").session(client)).andExpect(status().isOk())
            .andExpect(jsonPath("$[3].newStatus").value("READY"));
        var before = getJson(admin, "/api/statistics?period=ALL");
        write(staff, patch(path + "/status"), Map.of("status", "COMPLETED"), 200);
        var after = getJson(admin, "/api/statistics?period=ALL");
        var sumBefore = new BigDecimal(before.at("/totals/sumCompleted").asText());
        var sumAfter = new BigDecimal(after.at("/totals/sumCompleted").asText());
        assertThat(sumAfter.subtract(sumBefore)).isEqualByComparingTo("4200");
        assertThat(after.at("/totals/averageHours").isNumber()).isTrue();
        assertThat(after.path("popular").isArray()).isTrue();
        assertThat(after.path("daily").isArray()).isTrue();
        mvc.perform(get(path).session(client)).andExpect(status().isOk())
            .andExpect(jsonPath("$.summary.status").value("COMPLETED")).andExpect(jsonPath("$.history.length()").value(5));
        write(admin, delete(path), null, 409);
        write(admin, delete("/api/services/" + first), null, 409);
        write(admin, delete("/api/categories/" + category), null, 409);
    }

    /**
     * Проверяет полномочия администратора, доступ и изменения каталога.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void administratorCrudAndBlockedSessions() throws Exception {
        var admin = login("admin@cleanflow.test", "Admin123!");
        long adminId = getJson(admin, "/api/auth/me").path("id").asLong();
        write(admin, patch("/api/users/" + adminId + "/enabled"), Map.of("enabled", false), 409);
        write(admin, patch("/api/users/" + adminId + "/role"), Map.of("role", "CLIENT"), 409);
        write(admin, delete("/api/users/" + adminId), null, 409);
        String email = email();
        long target = register(email).path("id").asLong();
        var session = login(email, PASSWORD);
        write(admin, patch("/api/users/" + target + "/role"), Map.of("role", "EMPLOYEE"), 200);
        mvc.perform(get("/api/dashboard").session(session)).andExpect(status().isUnauthorized());
        session = login(email, PASSWORD);
        mvc.perform(get("/api/statistics").session(session)).andExpect(status().isOk());
        write(admin, patch("/api/users/" + target + "/enabled"), Map.of("enabled", false), 200);
        mvc.perform(get("/api/dashboard").session(session)).andExpect(status().isUnauthorized());
        write(admin, patch("/api/users/" + target + "/enabled"), Map.of("enabled", true), 200);
        write(admin, delete("/api/users/" + target), null, 204);

        long category = category(admin);
        String categoryPath = "/api/categories/" + category;
        write(admin, put(categoryPath), Map.of("name", "Категория " + UUID.randomUUID()), 200);
        long service = service(admin, category, "Проверка " + UUID.randomUUID(), 100, true);
        write(admin, patch("/api/services/" + service + "/active"), Map.of("active", false), 200);
        write(admin, delete("/api/services/" + service), null, 204);
        write(admin, delete(categoryPath), null, 204);
        mvc.perform(get(categoryPath).session(admin)).andExpect(status().isNotFound());
    }

    /**
     * Подтверждает каскадное удаление позиций и истории отменённого заказа.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void cancelledOrdersAreDeletedWithTheirChildren() throws Exception {
        var admin = login("admin@cleanflow.test", "Admin123!");
        String email = email();
        long user = register(email).path("id").asLong();
        var client = login(email, PASSWORD);
        long category = category(admin);
        long service = service(admin, category, "Услуга " + UUID.randomUUID(), 180, true);
        long id = write(client, post("/api/orders"), Map.of("items", List.of(item(service, 1))), 201)
            .at("/summary/id").asLong();
        write(admin, delete("/api/users/" + user), null, 409);
        write(client, patch("/api/orders/" + id + "/status"), Map.of("status", "CANCELLED"), 200);
        write(admin, delete("/api/orders/" + id), null, 204);
        assertThat(database.queryForObject("select count(*) from order_items where order_id=?", Long.class, id)).isZero();
        assertThat(database.queryForObject("select count(*) from order_status_history where order_id=?", Long.class, id)).isZero();
        write(admin, delete("/api/services/" + service), null, 204);
        write(admin, delete("/api/categories/" + category), null, 204);
        write(admin, delete("/api/users/" + user), null, 204);
    }

    /**
     * Читает сохранённые данные из повторно запущенного приложения.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void aNewApplicationInstanceReadsPersistedDataWithoutReseeding() throws Exception {
        String email = email();
        long user = register(email).path("id").asLong();
        var client = login(email, PASSWORD);
        long service = Objects.requireNonNull(database.queryForObject("select min(id) from services where active", Long.class),
                "Демонстрационный каталог должен содержать активную услугу");
        long order = write(client, post("/api/orders"), Map.of("items", List.of(item(service, 1))), 201).at("/summary/id").asLong();
        long before = Objects.requireNonNull(database.queryForObject("select count(*) from orders", Long.class));
        // Второй контекст подключается к той же базе, чтобы проверить запуск без повторного наполнения.
        try (var restarted = new SpringApplicationBuilder(CleanFlowApplication.class)
                .run("--server.port=0", "--app.demo=true", "--spring.datasource.url=" + databaseUrl(),
                    "--spring.datasource.username=" + databaseUser(), "--spring.datasource.password=" + databasePassword(),
                    "--logging.level.root=WARN")) {
            var persisted = restarted.getBean(JdbcTemplate.class);
            assertThat(persisted.queryForObject("select client_id from orders where id=?", Long.class, order)).isEqualTo(user);
            assertThat(persisted.queryForObject("select count(*) from orders", Long.class)).isEqualTo(before);
        }
    }

    /**
     * Проверяет связывание фильтров MVC и видимость каталога в реальных SQL-запросах.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void catalogFiltersAndRoleVisibility() throws Exception {
        var admin = login("admin@cleanflow.test", "Admin123!");
        var client = login("client@cleanflow.test", "Client123!");
        var staff = login("employee@cleanflow.test", "Employee123!");
        String suffix = UUID.randomUUID().toString();
        String name = "КАТАЛОГ " + suffix;
        long category = write(admin, post("/api/categories"), Map.of("name", name, "description", "Тест"), 201).path("id").asLong();
        write(admin, post("/api/categories"), Map.of("name", name.toLowerCase(java.util.Locale.ROOT)), 409);
        long visible = service(admin, category, "Ткань " + suffix, 600, true);
        long hidden = service(admin, category, "Ткань архив " + suffix, 800, false);
        mvc.perform(get("/api/categories").session(client).param("q", suffix))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].serviceCount").value(2));
        mvc.perform(get("/api/categories").session(client)).andExpect(status().isOk());
        mvc.perform(get("/api/categories/" + category).session(client))
            .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(name));
        mvc.perform(get("/api/services/" + visible).session(client))
            .andExpect(status().isOk()).andExpect(jsonPath("$.price").value(600));
        mvc.perform(get("/api/services/" + hidden).session(client)).andExpect(status().isNotFound());
        mvc.perform(get("/api/services/" + hidden).session(admin)).andExpect(status().isOk());
        mvc.perform(get("/api/services/" + Long.MAX_VALUE).session(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/api/services").session(client).param("q", suffix).param("categoryId", "" + category)
                .param("minPrice", "500").param("maxPrice", "900").param("maxDays", "3").param("active", "false"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(visible));
        mvc.perform(get("/api/services").session(admin).param("q", suffix).param("active", "false"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(hidden));
        mvc.perform(get("/api/services").session(admin)).andExpect(status().isOk());
        mvc.perform(get("/api/services").session(admin).param("maxDays", "0")).andExpect(status().isBadRequest());
        write(staff, post("/api/categories"), Map.of("name", "Недоступно"), 403);
    }

    /**
     * Проверяет справочник персонала и область видимости клиентских заказов.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void staffDirectoryAndClientOrdersHaveConsistentScope() throws Exception {
        var admin = login("admin@cleanflow.test", "Admin123!");
        var staff = login("employee@cleanflow.test", "Employee123!");
        var client = login("client@cleanflow.test", "Client123!");
        long id = getJson(client, "/api/auth/me").path("id").asLong();
        long employee = getJson(staff, "/api/auth/me").path("id").asLong();
        mvc.perform(get("/api/employees").session(staff)).andExpect(status().isOk())
            .andExpect(jsonPath("$[?(@.id == " + employee + ")]").isNotEmpty());
        mvc.perform(get("/api/clients").session(staff).param("q", "client@cleanflow.test").param("enabled", "true"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].account.id").value(id));
        mvc.perform(get("/api/clients/" + id).session(staff)).andExpect(status().isOk())
            .andExpect(jsonPath("$.account.id").value(id));
        mvc.perform(get("/api/clients/" + employee).session(staff)).andExpect(status().isNotFound());
        mvc.perform(get("/api/clients/" + id + "/orders").session(staff)).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].client.id").value(id));
        mvc.perform(get("/api/clients/" + id + "/orders").session(client)).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/" + id).session(admin)).andExpect(status().isOk())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(get("/api/users").session(admin).param("role", "EMPLOYEE").param("sort", "email"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].role").value("EMPLOYEE"));
        mvc.perform(get("/api/users").session(admin)).andExpect(status().isOk());
        mvc.perform(get("/api/users/" + Long.MAX_VALUE).session(admin)).andExpect(status().isNotFound());
    }

    /**
     * Проверяет периоды отчёта, ограничение сводки клиента и пустые агрегаты.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void statisticsPeriodsAndClientDashboard() throws Exception {
        var staff = login("employee@cleanflow.test", "Employee123!");
        var client = login("client@cleanflow.test", "Client123!");
        for (String period : List.of("WEEK", "MONTH", "MONTH_30")) {
            mvc.perform(get("/api/statistics").session(staff).param("period", period))
                .andExpect(status().isOk()).andExpect(jsonPath("$.to").value(today().toString()));
        }
        String future = today().plusYears(1).toString();
        mvc.perform(get("/api/statistics").session(staff).param("period", "CUSTOM").param("from", future).param("to", future))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totals.totalOrders").value(0))
            .andExpect(jsonPath("$.daily[0].value").value(0)).andExpect(jsonPath("$.popular").isEmpty());
        mvc.perform(get("/api/statistics").session(staff).param("period", "CUSTOM")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/statistics").session(staff).param("period", "CUSTOM").param("from", future))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/statistics").session(staff).param("period", "CUSTOM")
            .param("from", future).param("to", today().toString())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/statistics").session(client)).andExpect(status().isForbidden());
        long id = getJson(client, "/api/auth/me").path("id").asLong();
        var dashboard = getJson(client, "/api/dashboard");
        assertThat(dashboard.path("daily")).isEmpty();
        assertThat(dashboard.path("recent")).isNotEmpty().allSatisfy(row ->
            assertThat(row.at("/client/id").asLong()).isEqualTo(id));
        assertThat(getJson(staff, "/api/dashboard").path("daily")).hasSize(7);
        assertThat(getJson(staff, "/api/statistics?period=CUSTOM&from=" + today().minusDays(400) + "&to=" + today())
            .path("daily")).isNotEmpty().hasSizeLessThan(401);
    }

    /**
     * Проверяет порядок ближайших работ и исключение уже просроченных заказов из клиентской сводки.
     * @throws Exception при ошибке тестового запроса
     */
    @Test
    void dashboardOrdersUpcomingWorkByDueDate() throws Exception {
        var staff = login("employee@cleanflow.test", "Employee123!");
        String address = email();
        long owner = register(address).path("id").asLong();
        var client = login(address, PASSWORD);
        long service = Objects.requireNonNull(database.queryForObject("select min(id) from services where active", Long.class));
        var draft = Map.of("clientId", owner, "items", List.of(item(service, 1)));
        long later = write(staff, post("/api/orders"), draft, 201).at("/summary/id").asLong();
        long earlier = write(staff, post("/api/orders"), draft, 201).at("/summary/id").asLong();
        long overdue = write(staff, post("/api/orders"), draft, 201).at("/summary/id").asLong();
        write(staff, patch("/api/orders/" + later + "/status"), Map.of("status", "ACCEPTED", "dueDate", today().plusDays(6).toString()), 200);
        write(staff, patch("/api/orders/" + earlier + "/status"), Map.of("status", "ACCEPTED", "dueDate", today().plusDays(1).toString()), 200);
        write(staff, patch("/api/orders/" + overdue + "/status"), Map.of("status", "ACCEPTED"), 200);
        // Сдвигаем тестовые даты назад, чтобы проверить просрочку без ожидания календарного дня.
        database.update("""
            update orders set created_at = now() - interval '4 days', accepted_at = now() - interval '3 days',
                due_date = ? where id = ?
            """, today().minusDays(1), overdue);
        var dashboard = getJson(client, "/api/dashboard");
        assertThat(dashboard.path("upcoming")).extracting(row -> row.path("id").asLong()).containsExactly(earlier, later);
        assertThat(dashboard.at("/totals/overdue").asLong()).isEqualTo(1);
        assertThat(getJson(client, "/api/orders/" + overdue).at("/summary/overdue").asBoolean()).isTrue();
    }

    /**
     * Проверяет оформление сотрудником, срок по умолчанию и отказ при подмене позиции.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void staffOrderDefaultsAndInvalidChanges() throws Exception {
        var admin = login("admin@cleanflow.test", "Admin123!");
        var staff = login("employee@cleanflow.test", "Employee123!");
        var client = login("client@cleanflow.test", "Client123!");
        long clientId = getJson(client, "/api/auth/me").path("id").asLong();
        long category = category(admin);
        long service = service(admin, category, "Услуга " + UUID.randomUUID(), 200, true);
        var items = List.of(item(service, 1));
        write(staff, post("/api/orders"), Map.of("items", items), 400);
        write(staff, post("/api/orders"), Map.of("clientId", Long.MAX_VALUE, "items", items), 400);
        long employeeId = getJson(staff, "/api/auth/me").path("id").asLong();
        write(staff, post("/api/orders"), Map.of("clientId", employeeId, "items", items), 400);
        var blocked = register(email()).path("id").asLong();
        write(admin, patch("/api/users/" + blocked + "/enabled"), Map.of("enabled", false), 200);
        write(staff, post("/api/orders"), Map.of("clientId", blocked, "items", items), 400);
        write(client, post("/api/orders"), Map.of("items", List.of(Map.of("id", 1, "serviceId", service, "quantity", 1))), 400);
        var created = write(staff, post("/api/orders"), Map.of("clientId", clientId, "items", items), 201);
        String path = "/api/orders/" + created.at("/summary/id").asLong();
        assertThat(getJson(admin, path).path("deletable").asBoolean()).isTrue();
        var number = created.at("/summary/orderNumber").asText();
        mvc.perform(get("/api/orders").session(client).param("q", number)).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].orderNumber").value(number));
        write(staff, put(path), Map.of("items", items, "dueDate", today().toString()), 400);
        write(staff, put(path), Map.of("items", List.of(Map.of("id", Long.MAX_VALUE, "serviceId", service, "quantity", 1))), 400);
        var accepted = write(staff, patch(path + "/status"), Map.of("status", "ACCEPTED"), 200);
        assertThat(accepted.at("/summary/dueDate").asText()).isEqualTo(today().plusDays(3).toString());
        write(client, patch(path + "/status"), Map.of("status", "CANCELLED"), 403);
        write(staff, patch(path + "/status"), Map.of("status", "IN_PROGRESS", "dueDate", today().toString()), 400);
        write(staff, patch(path + "/status"), Map.of("status", "CANCELLED"), 200);
        assertThat(getJson(admin, path).path("deletable").asBoolean()).isTrue();
        var filtered = getJson(staff, "/api/orders?status=CANCELLED&dueFrom=" + today() + "&dueTo=" + today().plusDays(3)
            + "&employeeId=" + accepted.at("/summary/employee/id").asLong());
        assertThat(filtered.path("content")).anySatisfy(row -> assertThat(row.path("id")).isEqualTo(created.at("/summary/id")));
        mvc.perform(get("/api/orders/" + Long.MAX_VALUE).session(staff)).andExpect(status().isNotFound());
    }

    /**
     * Проверяет формат ошибок HTTP и ограничения DTO.
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @Test
    void validationAndCsrfReturnStructuredErrors() throws Exception {
        var admin = login("admin@cleanflow.test", "Admin123!");
        var invalid = write(new MockHttpSession(), post("/api/auth/register"),
            Map.of("email", "invalid", "password", "short", "fullName", "", "phone", "abc"), 400);
        assertThat(invalid.path("fieldErrors").fieldNames()).toIterable()
            .contains("email", "password", "fullName", "phone");
        write(new MockHttpSession(), post("/api/auth/login"),
            Map.of("email", email(), "password", PASSWORD), 401);
        mvc.perform(post("/api/categories").session(admin).contentType("application/json").content("{}"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF"));
        mvc.perform(get("/api/services/not-a-number").session(admin))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(get("/api/no-such-path").session(admin))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        write(admin, put("/api/profile/password"), Map.of("currentPassword", "Wrong123!", "newPassword", "Strong123!"), 400);
        write(admin, put("/api/profile/password"), Map.of("currentPassword", "я".repeat(37), "newPassword", "Strong123!"), 400);
    }

    /**
     * Проверяет ответ фильтров при отказе в доступе до вызова MVC.
     * @throws Exception при ошибке тестового запроса
     */
    @Test
    void securityChainWritesJsonForDownstreamAccessDenied() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/orders");
        request.setServletPath("/api/orders");
        request.setSession(login("admin@cleanflow.test", "Admin123!"));
        var response = new MockHttpServletResponse();
        security.doFilter(request, response, (req, res) -> { throw new AccessDeniedException("denied"); });
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(json.readTree(response.getContentAsByteArray()).path("code").asText()).isEqualTo("FORBIDDEN");
    }

    /**
     * Создаёт клиента через REST API.
     * @param email адрес нового клиента
     * @return профиль из HTTP-ответа
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    private JsonNode register(String email) throws Exception {
        return write(new MockHttpSession(), post("/api/auth/register"), registration(email), 201);
    }

    /**
     * Формирует поля регистрации.
     * @param email адрес нового клиента
     * @return тело запроса
     */
    private Map<String, Object> registration(String email) {
        return Map.of("email", email, "password", PASSWORD, "phone", "+7 (900) 000-00-00", "fullName", "Тестовый клиент", "role", "ADMIN");
    }

    /**
     * Выполняет вход с CSRF-токеном.
     * @param email адрес аккаунта
     * @param password пароль
     * @return сессия из успешного HTTP-ответа
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    @NonNull
    private MockHttpSession login(String email, String password) throws Exception {
        var session = new MockHttpSession();
        var result = performWrite(session, post("/api/auth/login"), Map.of("email", email, "password", password), 200);
        return (MockHttpSession) Objects.requireNonNull(result.getRequest().getSession(false),
                "Успешный вход должен создать сессию");
    }

    /**
     * Выполняет изменяющий запрос и читает его ответ.
     * @param session текущая сессия
     * @param request настройки запроса
     * @param data тело или {@code null}
     * @param expected ожидаемый статус
     * @return ответ в виде JSON
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    private JsonNode write(@NonNull MockHttpSession session, MockHttpServletRequestBuilder request, Object data,
                           int expected) throws Exception {
        var result = performWrite(session, request, data, expected);
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    /**
     * Получает CSRF-токен, устанавливает сессию и проверяет статус записи.
     * @param session текущая сессия
     * @param request настройки запроса
     * @param data тело или {@code null}
     * @param expected ожидаемый статус
     * @return результат MockMvc
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    private MvcResult performWrite(@NonNull MockHttpSession session, MockHttpServletRequestBuilder request, Object data,
                                   int expected) throws Exception {
        var token = getJson(session, "/api/auth/csrf");
        request.session(session).header(Objects.requireNonNull(token.path("headerName").asText()), token.path("token").asText());
        if (data != null) request.contentType("application/json").content(Objects.requireNonNull(json.writeValueAsBytes(data)));
        return mvc.perform(request).andExpect(status().is(expected)).andReturn();
    }

    /**
     * Выполняет запрос чтения и проверяет ответ 200.
     * @param session текущая сессия
     * @param path путь REST API
     * @return разобранный JSON-ответ
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    private JsonNode getJson(@NonNull MockHttpSession session, @NonNull String path) throws Exception {
        var response = mvc.perform(get(path).session(session)).andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    /**
     * Создаёт категорию с уникальным названием.
     * @param admin сессия администратора
     * @return ключ категории
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    private long category(@NonNull MockHttpSession admin) throws Exception {
        return write(admin, post("/api/categories"), Map.of("name", "Тест " + UUID.randomUUID()), 201).path("id").asLong();
    }

    /**
     * Создаёт услугу в указанной категории.
     * @param admin сессия администратора
     * @param category ключ категории
     * @param name название услуги
     * @param price цена за единицу
     * @param active доступность в каталоге
     * @return ключ услуги
     * @throws Exception если тестовый запрос или чтение ответа завершились ошибкой
     */
    private long service(@NonNull MockHttpSession admin, long category, String name, int price, boolean active) throws Exception {
        return write(admin, post("/api/services"), serviceInput(category, name, price, active), 201).path("id").asLong();
    }

    /**
     * Формирует параметры услуги с нормативом три дня.
     * @param category ключ категории
     * @param name название услуги
     * @param price цена за единицу
     * @param active доступность в каталоге
     * @return тело запроса
     */
    private Map<String, Object> serviceInput(long category, String name, int price, boolean active) {
        return Map.of("categoryId", category, "name", name, "price", price, "durationDays", 3, "active", active);
    }

    /**
     * Формирует позицию заявки.
     * @param service ключ услуги
     * @param quantity число изделий
     * @return тело позиции
     */
    private Map<String, Object> item(long service, int quantity) { return Map.of("serviceId", service, "quantity", quantity); }
    /**
     * Формирует новый адрес для независимых сценариев.
     * @return уникальный адрес в тестовом домене
     */
    private String email() { return "test-" + UUID.randomUUID() + "@cleanflow.test"; }
}
