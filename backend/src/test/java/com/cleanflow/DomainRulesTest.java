package com.cleanflow;

import com.cleanflow.dto.AccountDto.*;
import com.cleanflow.entity.OrderItem;
import com.cleanflow.enums.OrderStatus;
import com.cleanflow.exception.ApiException;
import com.cleanflow.specification.QuerySupport;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.Sort;
import static com.cleanflow.enums.OrderStatus.*;
import static org.assertj.core.api.Assertions.*;

/** Проверяет правила предметной области без Spring-контекста и базы данных. */
class DomainRulesTest {

    /** Создаёт независимый набор проверок правил и валидации. */
    DomainRulesTest() {}
    /** Проверяет граф переходов и возможность менять состав заказа. */
    @Test
    void statusesExposeOnlyValidTransitions() {
        assertThat(NEW.next()).containsExactly(ACCEPTED, CANCELLED);
        assertThat(ACCEPTED.next()).containsExactly(IN_PROGRESS, CANCELLED);
        assertThat(IN_PROGRESS.next()).containsExactly(READY);
        assertThat(READY.next()).containsExactly(COMPLETED);
        assertThat(COMPLETED.next()).isEmpty();
        assertThat(CANCELLED.next()).isEmpty();
        assertThat(OrderStatus.values()).filteredOn(status -> status.editable()).containsExactly(NEW, ACCEPTED);
    }

    /** Проверяет точность цены при сочетании дробной стоимости и количества. */
    @Test
    void subtotalHasNoFloatingPointRounding() {
        var item = new OrderItem();
        item.quantity = 999;
        item.unitPrice = new BigDecimal("10.07");
        assertThat(item.subtotal()).isEqualByComparingTo("10059.93");
    }

    /** Проверяет допустимые размеры и устойчивый порядок сортировки. */
    @Test
    void pageDefaultsUseOrderIdentifierAsTieBreaker() {
        var page = QuerySupport.page(null, null, " ", null, Set.of("createdAt"), "createdAt");
        assertThat(page.getPageNumber()).isZero();
        assertThat(page.getPageSize()).isEqualTo(10);
        assertThat(page.getSort().stream()).containsExactly(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
        assertThat(QuerySupport.page(1_000_000, 50, "name", "DeSc", Set.of("name"), "name").getPageNumber())
            .isEqualTo(1_000_000);
        assertThat(QuerySupport.page(1, 20, null, null, Set.of("name"), "name").getSort().getOrderFor("name"))
            .isEqualTo(Sort.Order.asc("name"));
    }

    /**
     * Проверяет границы номера страницы и допустимые варианты сортировки.
     * @param page номер страницы
     * @param size размер страницы
     * @param sort поле сортировки
     * @param direction направление сортировки
     */
    @ParameterizedTest
    @CsvSource({"-1,10,name,asc", "1000001,10,name,asc", "0,11,name,asc", "0,10,other,asc", "0,10,name,sideways"})
    void rejectsInvalidPageRequests(int page, int size, String sort, String direction) {
        assertThatThrownBy(() -> QuerySupport.page(page, size, sort, direction, Set.of("name"), "name"))
            .isInstanceOf(ApiException.class);
    }

    /** Проверяет диапазоны цены и смену дня в московской зоне. */
    @Test
    void dateAndPriceBoundaries() {
        assertThat(QuerySupport.date(Instant.parse("2026-01-01T21:00:00Z"))).isEqualTo(LocalDate.of(2026, 1, 2));
        assertThat(QuerySupport.start(LocalDate.of(2026, 1, 2))).isEqualTo(Instant.parse("2026-01-01T21:00:00Z"));
        assertThat(QuerySupport.text(null)).isEmpty();
        assertThat(QuerySupport.text("   ТЕКСТ   ")).isEqualTo("текст");
        QuerySupport.prices(BigDecimal.ZERO, BigDecimal.ZERO);
        QuerySupport.prices(BigDecimal.ONE, null);
        QuerySupport.prices(null, BigDecimal.ONE);
        assertThatThrownBy(() -> QuerySupport.prices(BigDecimal.ONE.negate(), null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> QuerySupport.prices(null, BigDecimal.ONE.negate())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> QuerySupport.prices(BigDecimal.ONE, BigDecimal.ZERO)).isInstanceOf(ApiException.class);
    }

    /** Проверяет входные ограничения и безопасное текстовое представление учётных данных. */
    @Test
    void registrationReportsInvalidFieldsAndDoesNotPrintPasswords() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var valid = new Registration("Клиент", "client@example.test", "1234567", "12345678");
            var invalid = new Registration("", "не email", "foo", "123");
            assertThat(factory.getValidator().validate(valid)).isEmpty();
            assertThat(factory.getValidator().validate(invalid)).extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrderElementsOf(List.of("fullName", "email", "phone", "password"));
            assertThat(valid.toString()).doesNotContain("12345678");
            assertThat(new Login("client@example.test", "private123").toString()).doesNotContain("private123");
            assertThat(new PasswordChange("first123", "second123").toString()).doesNotContain("first123", "second123");
        }
    }
}
