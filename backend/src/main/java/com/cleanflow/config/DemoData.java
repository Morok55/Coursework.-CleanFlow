package com.cleanflow.config;

import com.cleanflow.enums.Role;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Заполняет демонстрационную базу при включённом режиме demo. Отметка и данные записываются в одной транзакции. */
@Component
@ConditionalOnProperty(name = "app.demo", havingValue = "true")
public class DemoData implements ApplicationRunner {
    /** Выполняет вставки в общей транзакции и предоставляет источник для SQL-сценария. */
    private final JdbcTemplate db;
    /** Хеширует пароли создаваемых аккаунтов. */
    private final PasswordEncoder passwords;

    /**
     * Подключает источник данных приложения и кодировщик паролей.
     * @param db JDBC-интерфейс приложения
     * @param passwords кодировщик паролей
     */
    public DemoData(JdbcTemplate db, PasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    /**
     * Запускает наполнение, если другой запуск ещё не зафиксировал его в базе.
     * @param args аргументы запуска приложения
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (db.update("insert into demo_state(id) values (1) on conflict do nothing") == 0) return;
        account("Алексей Ветров", "admin", "Admin123!", Role.ADMIN, 1);
        account("Мария Лебедева", "employee", "Employee123!", Role.EMPLOYEE, 2);
        account("Илья Морозов", "employee2", "Employee123!", Role.EMPLOYEE, 3);
        var clients = List.of("Анна Ковалёва", "Павел Орлов", "Софья Волкова", "Дмитрий Соколов", "Елена Миронова",
                "Иван Захаров", "Ольга Никитина", "Артём Павлов", "Полина Лазарева", "Михаил Романов",
                "Валерия Кузнецова", "Андрей Егоров", "Наталья Фёдорова", "Кирилл Сидоров", "Ирина Гусева");
        for (int i = 0; i < clients.size(); i++) {
            account(clients.get(i), i == 0 ? "client" : "client" + (i + 1), "Client123!", Role.CLIENT, i + 4);
        }
        var dataSource = Objects.requireNonNull(db.getDataSource(), "Для демонстрационных данных нужен источник данных");
        new ResourceDatabasePopulator(new ClassPathResource("demo/catalog-and-orders.sql")).execute(dataSource);
    }

    /** Хеширует пароли демонстрационных пользователей тем же BCrypt-кодировщиком, что и при регистрации. */
    /**
     * Хеширует пароль и добавляет аккаунт, если его адрес ещё свободен.
     * @param name ФИО
     * @param login часть адреса перед доменом
     * @param password исходный демонстрационный пароль
     * @param role роль аккаунта
     * @param number номер для формирования телефона
     */
    private void account(String name, String login, String password, Role role, int number) {
        db.update("""
            insert into users(full_name,email,phone,password_hash,role,enabled,created_at,updated_at)
            values (?,?,?,?,?,true,now()-interval '65 days',now()-interval '65 days')
            on conflict (email) do nothing
            """, name, login + "@cleanflow.test", "+7 (900) 000-00-%02d".formatted(number),
                passwords.encode(password), role.name());
    }
}
