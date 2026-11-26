package com.cleanflow;

import com.cleanflow.enums.Role;
import com.cleanflow.entity.User;
import com.cleanflow.exception.GlobalExceptionHandler;
import com.cleanflow.repository.UserRepository;
import com.cleanflow.security.AccountAccessFilter;
import com.cleanflow.security.SessionUser;
import jakarta.servlet.FilterChain;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.lang.NonNull;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Проверяет сессии и формат ошибок без запуска сервера. */
class SecurityAndErrorsTest {

    /** Создаёт набор проверок фильтра и обработчика ошибок. */
    SecurityAndErrorsTest() {}
    /** Репозиторий для имитации смены роли, удаления записи и сбоя базы. */
    private final UserRepository users = mock(UserRepository.class);
    /** Обработчик, которому фильтр передаёт причину сбоя базы. */
    private final HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
    /** Фильтр под проверкой. */
    private final AccountAccessFilter filter = new AccountAccessFilter(users, resolver);
    /** Следующий фильтр, вызов которого означает, что запрос не прерван. */
    private final FilterChain chain = mock(FilterChain.class);

    /** Удаляет контекст тестового потока после каждого сценария. */
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    /**
     * Токен CSRF и анонимный запрос проходят без обращения к аккаунтам.
     * @throws Exception при ошибке обработки запроса
     */
    @Test
    void skipsLookupForCsrfAndAnonymousRequests() throws Exception {
        var response = new MockHttpServletResponse();
        var csrf = request("/api/auth/csrf");
        authenticate(Role.ADMIN, "old");
        filter.doFilter(csrf, response, chain);
        SecurityContextHolder.clearContext();
        var anonymous = request("/api/orders");
        filter.doFilter(anonymous, response, chain);
        verifyNoInteractions(users);
        verify(chain).doFilter(csrf, response);
        verify(chain).doFilter(anonymous, response);
    }

    /**
     * Удаление учётной записи завершает сессию, а совпадающая версия сохраняет доступ.
     * @throws Exception при ошибке обработки запроса
     */
    @Test
    void keepMatchingAccountAndClearDeletedAccount() throws Exception {
        var current = new User();
        current.role = Role.CLIENT;
        current.updatedAt = Instant.parse("2026-01-02T10:00:00Z");
        authenticate(current.role, current.updatedAt.toString());
        when(users.findById(8L)).thenReturn(Optional.of(current)).thenReturn(Optional.empty());
        var response = new MockHttpServletResponse();
        var first = request("/api/orders");
        var session = (MockHttpSession) Objects.requireNonNull(first.getSession());
        filter.doFilter(first, response, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(session.isInvalid()).isFalse();
        var second = request("/api/orders");
        second.setSession(session);
        filter.doFilter(second, response, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(session.isInvalid()).isTrue();
    }

    /**
     * Сбой базы прекращает цепочку и передаётся в общий обработчик.
     * @throws Exception при ошибке обработки запроса
     */
    @Test
    void delegateDatabaseFailureWithoutContinuing() throws Exception {
        var request = request("/api/orders");
        var response = new MockHttpServletResponse();
        var failure = new DataAccessResourceFailureException("offline");
        authenticate(Role.ADMIN, "version");
        when(users.findById(8L)).thenThrow(failure);
        filter.doFilter(request, response, chain);
        verify(resolver).resolveException(request, response, null, failure);
        verifyNoInteractions(chain);
        assertThat(new GlobalExceptionHandler().database().getStatusCode().value()).isEqualTo(503);
    }

    /**
     * Обработчик оставляет первое сообщение поля и подставляет текст для ошибок без кода.
     * @throws ReflectiveOperationException если не найдена сигнатура для тестового исключения
     */
    @Test
    void validationSurvivesMissingMessagesAndKeepsFirstError() throws ReflectiveOperationException {
        var result = new BeanPropertyBindingResult(new Object(), "request");
        result.addError(new FieldError("request", "name", "Первое"));
        result.addError(new FieldError("request", "name", "Второе"));
        result.addError(new FieldError("request", "email", null, false, null, null, null));
        result.addError(new FieldError("request", "password", null, false, new String[]{"Size"}, null, "wrong length"));
        var method = GlobalExceptionHandler.class.getMethod("validation", MethodArgumentNotValidException.class);
        var failure = new MethodArgumentNotValidException(new MethodParameter(Objects.requireNonNull(method), 0), result);
        assertThat(Objects.requireNonNull(new GlobalExceptionHandler().validation(failure).getBody()).fieldErrors())
            .containsEntry("name", "Первое").containsEntry("email", "Некорректное значение")
            .containsEntry("password", "Недопустимая длина");
    }

    /** Технические детали сбоя остаются вне HTTP-ответа. */
    @Test
    void unexpectedErrorsNeverExposeInternalDetails() {
        var handler = new GlobalExceptionHandler();
        var response = handler.unexpected(new IllegalStateException("internal SQL and credentials"));
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(Objects.requireNonNull(response.getBody()).message()).doesNotContain("SQL", "credentials");
        assertThat(handler.integrity().getStatusCode().value()).isEqualTo(409);
    }

    /**
     * Подготавливает запрос с указанным маршрутом.
     * @param path путь запроса
     * @return запрос для цепочки фильтров
     */
    @NonNull
    private MockHttpServletRequest request(@NonNull String path) {
        var request = new MockHttpServletRequest();
        request.setServletPath(path);
        return request;
    }

    /**
     * Сохраняет тестового пользователя в контексте текущего потока.
     * @param role роль пользователя
     * @param version версия записи из сессии
     */
    private void authenticate(Role role, String version) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(new SessionUser(8L, role, version), null));
    }
}
