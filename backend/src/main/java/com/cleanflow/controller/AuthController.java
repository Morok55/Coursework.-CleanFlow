package com.cleanflow.controller;

import com.cleanflow.dto.AccountDto.*;
import com.cleanflow.entity.User;
import com.cleanflow.security.SessionUser;
import com.cleanflow.service.AccountService;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.web.bind.annotation.*;

/** Открывает REST-методы регистрации, входа и профиля. Сессия хранится на сервере. */
@RestController
@RequestMapping("/api")
public class AuthController {
    /** Проверяет учётные данные и изменяет профиль. */
    private final AccountService accounts;
    /** Хранит контекст безопасности в HTTP-сессии. */
    private final HttpSessionSecurityContextRepository contexts;
    /** Хранит токен, который сбрасывается при входе и выходе. */
    private final HttpSessionCsrfTokenRepository csrf;

    /**
     * Связывает управление аккаунтом с серверной сессией.
     * @param accounts сервис учётных записей
     * @param contexts хранилище контекста безопасности
     * @param csrf хранилище CSRF-токенов
     */
    public AuthController(AccountService accounts, HttpSessionSecurityContextRepository contexts, HttpSessionCsrfTokenRepository csrf) {
        this.accounts = accounts;
        this.contexts = contexts;
        this.csrf = csrf;
    }

    /**
     * Отдаёт токен, который браузер передаёт с запросами на изменение данных.
     * @param token токен текущей сессии, предоставленный Spring Security
     * @return имя заголовка и значение токена
     */
    @GetMapping("/auth/csrf")
    public CsrfToken csrf(CsrfToken token) {
        return token;
    }

    /**
     * Регистрирует клиентскую учётную запись.
     * @param input регистрационные данные
     * @return профиль нового клиента
     */
    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Account register(@Valid @RequestBody Registration input) {
        return accounts.register(input);
    }

    /**
     * Проверяет пароль, меняет идентификатор сессии и сбрасывает старый CSRF-токен.
     * @param input email и пароль
     * @param request запрос с текущей сессией
     * @param response ответ для сохранения контекста безопасности
     * @return профиль вошедшего пользователя
     * @see AccountService#verify(Login)
     */
    @PostMapping("/auth/login")
    public Account login(@Valid @RequestBody Login input, HttpServletRequest request, HttpServletResponse response) {
        var user = accounts.verify(input);
        request.getSession(true);
        request.changeSessionId();
        csrf.saveToken(null, request, response);
        return authenticate(user, request, response);
    }

    /**
     * Завершает сессию и сбрасывает её CSRF-токен.
     * @param request запрос с завершаемой сессией
     * @param response HTTP-ответ операции выхода
     */
    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        new org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler()
                .logout(request, response, SecurityContextHolder.getContext().getAuthentication());
        csrf.saveToken(null, request, response);
    }

    /**
     * Возвращает профиль пользователя из текущей сессии.
     * @param user пользователь сессии
     * @return профиль без данных аутентификации
     */
    @GetMapping({"/auth/me", "/profile"})
    public Account current(@AuthenticationPrincipal SessionUser user) {
        return accounts.account(user.id());
    }

    /**
     * Обновляет профиль и сохраняет актуальную версию доступа в текущей сессии.
     * @param user пользователь сессии
     * @param input новые контактные данные
     * @param request запрос с текущей сессией
     * @param response ответ для сохранения контекста безопасности
     * @return обновлённый профиль
     */
    @PutMapping("/profile")
    public Account profile(@AuthenticationPrincipal SessionUser user, @Valid @RequestBody Profile input,
                           HttpServletRequest request, HttpServletResponse response) {
        return authenticate(accounts.update(user.id(), input), request, response);
    }

    /**
     * Меняет пароль, обновляет версию доступа и заменяет идентификатор текущей сессии.
     * @param user пользователь сессии
     * @param input текущий и новый пароли
     * @param request запрос с текущей сессией
     * @param response ответ для сохранения контекста безопасности
     */
    @PutMapping("/profile/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal SessionUser user, @Valid @RequestBody PasswordChange input,
                         HttpServletRequest request, HttpServletResponse response) {
        authenticate(accounts.changePassword(user.id(), input), request, response);
        request.changeSessionId();
    }

    /** Сохраняет в сессии роль и версию учётной записи, оставляя данные аутентификации вне профиля. */
    /**
     * Обновляет в сессии идентификатор пользователя, его роль и версию аккаунта.
     * @param user сохранённая учётная запись
     * @param request запрос с текущей сессией
     * @param response ответ для сохранения контекста
     * @return профиль для HTTP-ответа
     */
    private Account authenticate(User user, HttpServletRequest request, HttpServletResponse response) {
        var principal = new SessionUser(Objects.requireNonNull(user.id), user.role, user.updatedAt.toString());
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.role.name())));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        return AccountService.view(user);
    }
}
