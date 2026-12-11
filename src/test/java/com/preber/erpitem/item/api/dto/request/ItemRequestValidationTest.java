package com.preber.erpitem.item.api.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import com.preber.erpitem.item.domain.model.ItemUnit;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ItemRequestValidationTest {

    private static final long MAX_UNIT_PRICE = 99_999_999_999_999_999L;

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static ItemCreateRequest createRequest(String name, long unitPrice) {
        return new ItemCreateRequest("EN-FLT-001", name, 1L, null, ItemUnit.EA, 0L, unitPrice);
    }

    private static ItemUpdateRequest updateRequest(String name, long unitPrice) {
        return new ItemUpdateRequest(name, 1L, null, ItemUnit.EA, 0L, unitPrice);
    }

    private static Set<String> invalidFields(Set<? extends ConstraintViolation<?>> violations) {
        return violations.stream().map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }

    @Test
    @DisplayName("부품명은 앞뒤 공백을 지운 값으로 저장한다")
    void stripName() {
        assertThat(createRequest("  오일필터  ", 0).name()).isEqualTo("오일필터");
        assertThat(updateRequest("  오일필터  ", 0).name()).isEqualTo("오일필터");
    }

    @Test
    @DisplayName("앞뒤 공백을 지우면 100자인 부품명은 통과한다")
    void allowHundredCharsAfterStrip() {
        String name = " " + "가".repeat(100) + " ";

        assertThat(validator.validate(createRequest(name, 0))).isEmpty();
        assertThat(validator.validate(updateRequest(name, 0))).isEmpty();
    }

    @Test
    @DisplayName("앞뒤 공백을 지워도 101자인 부품명은 실패한다")
    void rejectOverHundredCharsAfterStrip() {
        String name = " " + "가".repeat(101) + " ";

        assertThat(invalidFields(validator.validate(createRequest(name, 0)))).containsExactly("name");
        assertThat(invalidFields(validator.validate(updateRequest(name, 0)))).containsExactly("name");
    }

    @Test
    @DisplayName("공백만 있는 부품명은 실패한다")
    void rejectBlankName() {
        assertThat(invalidFields(validator.validate(createRequest("   ", 0)))).containsExactly("name");
        assertThat(invalidFields(validator.validate(updateRequest("   ", 0)))).containsExactly("name");
    }

    @Test
    @DisplayName("단가는 정수 17자리까지 허용한다")
    void allowSeventeenDigitUnitPrice() {
        assertThat(validator.validate(createRequest("오일필터", MAX_UNIT_PRICE))).isEmpty();
        assertThat(validator.validate(updateRequest("오일필터", MAX_UNIT_PRICE))).isEmpty();
    }

    @Test
    @DisplayName("단가가 정수 18자리면 실패한다")
    void rejectEighteenDigitUnitPrice() {
        long eighteenDigits = MAX_UNIT_PRICE + 1;

        assertThat(invalidFields(validator.validate(createRequest("오일필터", eighteenDigits)))).containsExactly("unitPrice");
        assertThat(invalidFields(validator.validate(updateRequest("오일필터", eighteenDigits)))).containsExactly("unitPrice");
    }
}
