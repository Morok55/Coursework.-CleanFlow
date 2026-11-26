package com.cleanflow;

import com.cleanflow.dto.AccountDto.*;
import com.cleanflow.entity.User;
import com.cleanflow.enums.Role;
import com.cleanflow.exception.ApiException;
import com.cleanflow.repository.OrderRepository;
import com.cleanflow.repository.UserRepository;
import com.cleanflow.security.SessionUser;
import com.cleanflow.service.AccountService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Проверяет, что ограничения аккаунтов выполняются до записи в репозиторий. */
class AccountRulesTest {

    /** Создаёт набор проверок аккаунтов с отдельными подстановками репозиториев. */
    AccountRulesTest() {}
    /** Хранилище профилей в модульных сценариях. */
    private final UserRepository users = mock(UserRepository.class);
    /** Хранилище связей аккаунтов с заказами. */
    private final OrderRepository orders = mock(OrderRepository.class);
    /** Кодировщик, вызовы которого проверяются отдельно от BCrypt. */
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    /** Сервис с контролируемыми зависимостями. */
    private final AccountService accounts = new AccountService(users, orders, passwords);

    /** Проверяет лимит в байтах UTF-8 и минимальное число цифр телефона. */
    @Test
    void registrationRejectsOverlongUtf8PasswordAndShortPhone() {
        assertThatThrownBy(() -> accounts.register(new Registration("Имя", "a@example.test", "1234567", "я".repeat(37))))
            .isInstanceOf(ApiException.class).hasMessageContaining("72 байт");
        assertThatThrownBy(() -> accounts.register(new Registration("Имя", "a@example.test", "+12-345", "secret123")))
            .isInstanceOf(ApiException.class).hasMessageContaining("семью цифрами");
        verifyNoInteractions(passwords);
        verify(users, times(2)).existsByEmail("a@example.test");
        verifyNoMoreInteractions(users);
    }

    /** Проверяет нормализацию email, хеш и назначение роли по умолчанию. */
    @Test
    void registerPassesOnlyHashToRepository() {
        when(passwords.encode("secret123")).thenReturn("hash");
        // Mockito передаёт служебный null только во время настройки перехвата.
        @SuppressWarnings("null")
        var save = when(users.saveAndFlush(any(User.class)));
        save.thenAnswer(call -> {
            User user = call.getArgument(0);
            user.id = 9L;
            assertThat(user.email).isEqualTo("abc@example.test");
            assertThat(user.passwordHash).isEqualTo("hash");
            return user;
        });
        var profile = accounts.register(new Registration(" Имя ", " ABC@example.test ", "1234567", "secret123"));
        assertThat(profile.id()).isEqualTo(9L);
        assertThat(profile.fullName()).isEqualTo("Имя");
        assertThat(profile.role()).isEqualTo(Role.CLIENT);
    }

    /** Проверяет, что заблокированный пользователь и слишком длинные пароли отклоняются до BCrypt. */
    @Test
    void refuseLoginWhenBlockedOrPasswordExceedsByteLimit() {
        var user = new User();
        user.enabled = false;
        when(users.findByEmail("a@example.test")).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> accounts.verify(new Login("A@example.test", "secret123")))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status).isEqualTo(HttpStatus.UNAUTHORIZED));
        user.enabled = true;
        assertThatThrownBy(() -> accounts.verify(new Login("A@example.test", "я".repeat(37))))
            .isInstanceOf(ApiException.class);
        verifyNoInteractions(passwords);
    }

    /** Проверяет повторную сверку прав при блокировке и смене роли администратора. */
    @Test
    void revokeStaleAdminRightsBeforeUpdatingTarget() {
        var admin = new User();
        admin.role = Role.ADMIN;
        admin.enabled = false;
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        var session = new SessionUser(1L, Role.ADMIN, "old");
        assertThatThrownBy(() -> accounts.changeEnabled(session, 2L, true))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status).isEqualTo(HttpStatus.FORBIDDEN));
        admin.enabled = true;
        admin.role = Role.EMPLOYEE;
        assertThatThrownBy(() -> accounts.changeRole(session, 2L, Role.ADMIN)).isInstanceOf(ApiException.class);
        verify(users, never()).findById(2L);
    }

    /** Защищает учётную запись, указанную только в истории статусов. */
    @Test
    void retainUserReferencedOnlyByStatusHistory() {
        var admin = new User();
        admin.role = Role.ADMIN;
        when(users.findById(1L)).thenReturn(Optional.of(admin));
        when(users.findById(2L)).thenReturn(Optional.of(new User()));
        when(orders.existsByHistoryChangedById(2L)).thenReturn(true);
        assertThatThrownBy(() -> accounts.delete(new SessionUser(1L, Role.ADMIN, "current"), 2L))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.status).isEqualTo(HttpStatus.CONFLICT));
        verify(users).lockAdministration();
        verify(users).findById(1L);
        verify(users).findById(2L);
        verifyNoMoreInteractions(users);
    }
}
