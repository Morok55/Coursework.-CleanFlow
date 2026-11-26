package com.cleanflow.service;

import com.cleanflow.dto.AccountDto.*;
import com.cleanflow.dto.OrderDto.Person;
import com.cleanflow.dto.PageResult;
import com.cleanflow.entity.User;
import com.cleanflow.enums.Role;
import com.cleanflow.exception.ApiException;
import com.cleanflow.repository.*;
import com.cleanflow.security.SessionUser;
import static com.cleanflow.specification.QuerySupport.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Регистрация, профиль и управление учётными записями. */
@Service
@Transactional(readOnly = true)
public class AccountService {
    /** Хранилище учётных записей и блокировка административных операций. */
    private final UserRepository users;
    /** Связи аккаунтов с заказами и историей. */
    private final OrderRepository orders;
    /** Проверка и хеширование паролей BCrypt. */
    private final PasswordEncoder passwords;

    /**
     * Подключает хранилища аккаунтов и заказов и кодировщик паролей.
     * @param users хранилище аккаунтов
     * @param orders хранилище заказов
     * @param passwords кодировщик паролей
     */
    public AccountService(UserRepository users, OrderRepository orders, PasswordEncoder passwords) {
        this.users = users;
        this.orders = orders;
        this.passwords = passwords;
    }

    /**
     * Регистрирует клиента. Нормализует email и сохраняет BCrypt-хеш пароля.
     *
     * @param input регистрационные данные
     * @return профиль нового клиента
     * @throws ApiException если email занят, телефон некорректен или пароль превышает лимит BCrypt
     */
    @Transactional
    public Account register(Registration input) {
        var user = new User();
        assignProfile(user, new Profile(input.fullName(), input.email(), input.phone()));
        user.role = Role.CLIENT;
        user.passwordHash = passwords.encode(checkPassword(input.password()));
        return view(users.saveAndFlush(user));
    }

    /**
     * Проверяет пароль по сохранённому хешу. Ответ при неверном пароле и при блокировке одинаков.
     *
     * @param input email и пароль из формы входа
     * @return активная учётная запись
     * @throws ApiException при неудачной аутентификации
     */
    public User verify(Login input) {
        var user = users.findByEmail(normalizeEmail(input.email())).orElse(null);
        if (user == null || !user.enabled || input.password().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(input.password(), user.passwordHash)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_LOGIN", "Неверный email или пароль, либо учётная запись заблокирована");
        }
        return user;
    }

    /**
     * Возвращает открытые поля профиля.
     *
     * @param id идентификатор учётной записи
     * @return профиль пользователя
     * @throws ApiException если учётная запись не найдена
     */
    public Account account(Long id) {
        return view(find(id));
    }

    /**
     * Сохраняет контактные данные с проверкой уникальности email.
     *
     * @param id идентификатор пользователя
     * @param input имя, email и телефон
     * @return учётная запись для обновления версии текущей сессии
     * @throws ApiException если пользователь не найден или данные недопустимы
     */
    @Transactional
    public User update(Long id, Profile input) {
        var user = find(id);
        assignProfile(user, input);
        return users.saveAndFlush(user);
    }

    /**
     * Проверяет текущий пароль перед сохранением BCrypt-хеша нового.
     *
     * @param id идентификатор пользователя
     * @param input текущий и новый пароли
     * @return учётная запись для обновления версии сессии
     * @throws ApiException если пользователь не найден или один из паролей недопустим
     */
    @Transactional
    public User changePassword(Long id, PasswordChange input) {
        var user = find(id);
        if (input.currentPassword().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(input.currentPassword(), user.passwordHash)) {
            throw ApiException.invalid("Текущий пароль указан неверно");
        }
        user.passwordHash = passwords.encode(checkPassword(input.newPassword()));
        return users.saveAndFlush(user);
    }

    /**
     * Ищет по всем учётным записям с фильтрами по роли и активности.
     *
     * @param query поиск, фильтры и параметры страницы
     * @return страница профилей
     */
    public PageResult<Account> search(UsersQuery query) {
        return PageResult.of(users.findAll(spec(query, query.role()), page(query.page(), query.size(),
                query.sort(), query.direction(), Set.of("fullName", "email", "createdAt"), "fullName")).map(AccountService::view));
    }

    /**
     * Ищет среди клиентов и добавляет число заказов для каждого.
     *
     * @param query поиск, признак активности и параметры страницы
     * @return страница клиентов
     */
    public PageResult<Client> clients(UsersQuery query) {
        return PageResult.of(users.findAll(spec(query, Role.CLIENT), page(query.page(), query.size(),
                query.sort(), query.direction(), Set.of("fullName", "email", "createdAt"), "fullName")).map(this::client));
    }

    /**
     * Возвращает профиль клиента и число его заказов.
     *
     * @param id идентификатор учётной записи
     * @return карточка клиента
     * @throws ApiException если запись отсутствует или у неё другая роль
     */
    public Client client(Long id) {
        var user = find(id);
        if (user.role != Role.CLIENT) throw ApiException.missing("Клиент не найден");
        return client(user);
    }

    /**
     * Собирает сотрудников и администраторов для фильтра по ответственному.
     *
     * @return идентификаторы и имена персонала в порядке ФИО
     */
    public List<Person> employees() {
        return users.findAll((root, query, cb) -> cb.notEqual(root.get("role"), Role.CLIENT),
                Sort.by("fullName")).stream().map(user -> new Person(user.id, user.fullName)).toList();
    }

    /**
     * Меняет роль другой учётной записи после проверки полномочий под блокировкой.
     *
     * @param actor администратор, выполняющий операцию
     * @param id идентификатор изменяемой записи
     * @param role новая роль
     * @return обновлённый профиль
     * @throws ApiException если операция запрещена или запись отсутствует
     */
    @Transactional
    public Account changeRole(SessionUser actor, Long id, Role role) {
        var user = administrationTarget(actor, id);
        user.role = role;
        return view(users.saveAndFlush(user));
    }

    /**
     * Блокирует или разблокирует другую учётную запись. Активность проверяется при следующем запросе с существующей сессией.
     *
     * @param actor администратор, выполняющий операцию
     * @param id идентификатор изменяемой записи
     * @param enabled признак активности после операции
     * @return обновлённый профиль
     * @throws ApiException если операция запрещена или запись отсутствует
     */
    @Transactional
    public Account changeEnabled(SessionUser actor, Long id, boolean enabled) {
        var user = administrationTarget(actor, id);
        user.enabled = enabled;
        return view(users.saveAndFlush(user));
    }

    /**
     * Удаляет учётную запись, если она не связана с заказами или историей статусов.
     *
     * @param actor администратор, выполняющий удаление
     * @param id идентификатор удаляемой записи
     * @throws ApiException если операция запрещена, запись отсутствует или используется в заказах
     */
    @Transactional
    public void delete(SessionUser actor, Long id) {
        var user = administrationTarget(actor, id);
        if (orders.existsByClientIdOrEmployeeId(id, id) || orders.existsByHistoryChangedById(id)) {
            throw ApiException.conflict("Пользователь связан с заказами. Заблокируйте его учётную запись");
        }
        users.delete(user);
        users.flush();
    }

    /**
     * Берёт транзакционную блокировку и перепроверяет право администратора. Запрет изменения своей записи защищает последнего активного администратора.
     * @param actor инициатор операции
     * @param id изменяемая запись
     * @return учётная запись для изменения
     * @throws ApiException при отсутствии записи, необходимых полномочий или попытке изменить свой аккаунт
     */
    @NonNull
    private User administrationTarget(SessionUser actor, Long id) {
        users.lockAdministration();
        var current = find(actor.id());
        if (!current.enabled || current.role != Role.ADMIN) throw ApiException.forbidden("Требуется роль администратора");
        if (actor.id().equals(id)) throw ApiException.conflict("Нельзя выполнить это действие со своей учётной записью");
        return find(id);
    }

    /**
     * Объединяет фильтры по роли, активности и текстовому поиску.
     * @param query параметры списка
     * @param role роль или {@code null} для всех ролей
     * @return условия выборки
     */
    private Specification<User> spec(UsersQuery query, Role role) {
        return (root, dbQuery, cb) -> cb.and(
            role == null ? cb.conjunction() : cb.equal(root.get("role"), role),
            query.enabled() == null ? cb.conjunction() : cb.equal(root.get("enabled"), query.enabled()),
            text(query.q()).isEmpty() ? cb.conjunction() : cb.or(
                contains(cb, root.get("fullName"), query.q()),
                contains(cb, root.get("email"), query.q()),
                contains(cb, root.get("phone"), query.q())));
    }

    /**
     * Добавляет к профилю количество заказов владельца.
     * @param user учётная запись клиента
     * @return представление для персонала
     */
    private Client client(User user) {
        return new Client(view(user), orders.countByClientId(user.id));
    }

    /**
     * Загружает обязательную учётную запись.
     * @param id идентификатор аккаунта
     * @return найденная запись
     * @throws ApiException если аккаунт отсутствует
     */
    @NonNull
    private User find(long id) {
        var user = users.findById(id).orElse(null);
        if (user == null) throw ApiException.missing("Пользователь не найден");
        return user;
    }

    /**
     * Проверяет адрес и телефон перед обновлением контактов.
     * @param user изменяемая запись
     * @param profile контактные данные
     * @throws ApiException если адрес занят или в телефоне меньше семи цифр
     */
    private void assignProfile(User user, Profile profile) {
        String email = normalizeEmail(profile.email());
        if (!email.equals(user.email) && users.existsByEmail(email)) {
            throw ApiException.conflict("Этот email уже зарегистрирован");
        }
        if (profile.phone().replaceAll("[^0-9]", "").length() < 7) {
            throw ApiException.invalid("Укажите телефон минимум с семью цифрами");
        }
        user.fullName = profile.fullName().strip();
        user.email = email;
        user.phone = profile.phone().strip();
    }

    /**
     * Проверяет длину в байтах UTF-8 согласно пределу BCrypt.
     * @param password пароль до хеширования
     * @return проверенный исходный пароль
     * @throws ApiException если пароль занимает больше 72 байт
     */
    private static String checkPassword(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.invalid("Пароль слишком длинный для BCrypt. Используйте до 72 байт");
        }
        return password;
    }

    /**
     * Приводит email к виду, который используется при сохранении и поиске.
     *
     * @param email адрес из формы
     * @return адрес в нижнем регистре без пробелов по краям
     */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Преобразует сущность в профиль для REST API.
     *
     * @param user учётная запись
     * @return профиль без хеша пароля
     */
    public static Account view(User user) {
        return new Account(user.id, user.fullName, user.email, user.phone, user.role, user.enabled, user.createdAt);
    }
}
