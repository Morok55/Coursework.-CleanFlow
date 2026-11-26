package com.cleanflow.config;

import com.cleanflow.exception.ApiError;
import com.cleanflow.repository.UserRepository;
import com.cleanflow.security.AccountAccessFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Настраивает серверные сессии, CSRF-защиту и проверку ролей в REST API. */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    /** Создаёт конфигурацию фильтров для контейнера Spring. */
    public SecurityConfig() {}
    /**
     * Выбирает алгоритм хеширования паролей.
     * @return кодировщик BCrypt
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Использует HTTP-сессию для хранения контекста пользователя.
     * @return хранилище контекста безопасности
     */
    @Bean
    HttpSessionSecurityContextRepository securityContexts() {
        return new HttpSessionSecurityContextRepository();
    }

    /**
     * Привязывает токен CSRF к HTTP-сессии.
     * @return хранилище CSRF-токенов
     */
    @Bean
    HttpSessionCsrfTokenRepository csrfTokens() {
        return new HttpSessionCsrfTokenRepository();
    }

    /**
     * Настраивает публичные маршруты и проверяет учётную запись перед авторизацией запроса.
     * @param http построитель Spring Security
     * @param users хранилище аккаунтов
     * @param json сериализатор ошибок
     * @param contexts хранилище контекста сессии
     * @param csrf хранилище CSRF-токена
     * @param errors обработчик ошибок базы
     * @return цепочка фильтров
     * @throws Exception если Spring Security не может собрать цепочку фильтров
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, UserRepository users, ObjectMapper json,
                                            HttpSessionSecurityContextRepository contexts,
                                            HttpSessionCsrfTokenRepository csrf,
                                            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return http
            .securityContext(security -> security.securityContextRepository(contexts))
            .csrf(config -> config.csrfTokenRepository(csrf))
            .requestCache(cache -> cache.disable())
            .logout(logout -> logout.disable())
            .addFilterBefore(new AccountAccessFilter(users, errors), AnonymousAuthenticationFilter.class)
            .exceptionHandling(handling -> handling
                .authenticationEntryPoint((req, res, e) -> write(res, json, 401, "UNAUTHENTICATED", "Войдите в систему"))
                .accessDeniedHandler((req, res, e) -> {
                    if (e instanceof org.springframework.security.web.csrf.CsrfException) {
                        write(res, json, 403, "CSRF", "Защита формы устарела. Повторите действие");
                    } else {
                        write(res, json, 403, "FORBIDDEN", "У вас нет доступа к этой операции");
                    }
                }))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
                .anyRequest().authenticated())
            .build();
    }

    /**
     * Записывает отказ в доступе в едином JSON-формате API.
     * @param response HTTP-ответ
     * @param json сериализатор ошибок
     * @param status HTTP-статус
     * @param code машинный код ошибки
     * @param message сообщение клиенту
     * @throws IOException если ответ записать не удалось
     */
    private void write(HttpServletResponse response, ObjectMapper json, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        json.writeValue(response.getOutputStream(), ApiError.of(code, message));
    }
}
