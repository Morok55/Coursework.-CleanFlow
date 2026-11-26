package com.cleanflow.security;

import com.cleanflow.repository.UserRepository;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.dao.DataAccessException;
import org.springframework.lang.NonNull;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Сверяет роль и версию сессии с учётной записью в базе. При удалении, блокировке или изменении записи завершает устаревшую сессию. */
public class AccountAccessFilter extends OncePerRequestFilter {
    /** Загружает текущую версию аккаунта из базы. */
    private final UserRepository users;
    /** Передаёт сбой базы в обработчик HTTP-ошибок. */
    private final HandlerExceptionResolver errors;

    /**
     * Подключает проверку серверной сессии и обработчик ошибок базы.
     * @param users репозиторий аккаунтов
     * @param errors обработчик исключений Spring MVC
     */
    public AccountAccessFilter(UserRepository users, HandlerExceptionResolver errors) {
        this.users = users;
        this.errors = errors;
    }

    /**
     * Сверяет роль и версию аккаунта с записью в базе.
     * @param request текущий HTTP-запрос
     * @param response HTTP-ответ
     * @param chain последующие фильтры
     * @throws ServletException при сбое следующих фильтров
     * @throws IOException при ошибке ввода-вывода
     */
    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SessionUser session) {
            com.cleanflow.entity.User user;
            try {
                user = users.findById(session.id()).orElse(null);
            } catch (DataAccessException failure) {
                errors.resolveException(request, response, null, failure);
                return;
            }
            if (user == null || !user.enabled || user.role != session.role() || !user.updatedAt.toString().equals(session.version())) {
                var currentSession = request.getSession(false);
                if (currentSession != null) currentSession.invalidate();
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    /**
     * Позволяет запросить CSRF-токен без проверки учётной записи, связанной с прежней сессией.
     * @param request входящий HTTP-запрос
     * @return {@code true} для маршрута получения CSRF-токена
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return request.getServletPath().equals("/api/auth/csrf");
    }
}
