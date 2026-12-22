package com.preber.erpitem.category.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.preber.erpcommon.security.autoconfigure.ErpSecurityAutoConfiguration;
import com.preber.erpcommon.security.testfixture.TestTokenFactory;
import com.preber.erpcommon.web.autoconfigure.ErpCommonWebAutoConfiguration;
import com.preber.erpitem.category.api.dto.response.CategoryInternalResponse;
import com.preber.erpitem.category.application.service.CategoryService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 분류 내부 API(ID 목록 조회)의 요청 바인딩, 입력 검증과 응답 형식을 검증한다.
 * 역할별 접근과 인증은 {@link CategoryInternalControllerAuthorizationTest}에서 확인한다.
 */
@WebMvcTest(CategoryInternalController.class)
@ImportAutoConfiguration({ErpCommonWebAutoConfiguration.class, ErpSecurityAutoConfiguration.class})
class CategoryInternalControllerTest {

    private static final TestTokenFactory TOKENS = TestTokenFactory.fromTestKeys();

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private CategoryService categoryService;

    private MvcTestResult get(String query) {
        return mvc.get().uri("/internal/v1/categories" + query)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKENS.validToken("ADMIN"))
                .exchange();
    }

    private static void assertInvalidFields(MvcTestResult result, String... fields) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(400);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("INVALID_INPUT_VALUE");
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder((Object[]) fields);
    }

    @Test
    @DisplayName("반복 쿼리의 categoryIds를 요청 순서대로 서비스에 넘기고 내부 응답 필드로 200을 반환한다")
    void returnsCategoriesInOrder() {
        given(categoryService.getCategoriesByIds(List.of(20L, 10L), false)).willReturn(List.of(
                new CategoryInternalResponse(20L, "ENG-FLT", "필터", 10L),
                new CategoryInternalResponse(10L, "ENG", "엔진", null)));

        MvcTestResult result = get("?categoryIds=20&categoryIds=10");

        assertThat(result).hasStatusOk();
        verify(categoryService).getCategoriesByIds(List.of(20L, 10L), false);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(200);
        assertThat(result).bodyJson().extractingPath("$.data[*].id").asArray().containsExactly(20, 10);
        assertThat(result).bodyJson().extractingPath("$.data[0].code").isEqualTo("ENG-FLT");
        assertThat(result).bodyJson().extractingPath("$.data[0].name").isEqualTo("필터");
        assertThat(result).bodyJson().extractingPath("$.data[0].parentCategoryId").isEqualTo(10);
        assertThat(result).bodyJson().extractingPath("$.data[1].parentCategoryId").isNull();
    }

    @Test
    @DisplayName("includeChildren=true면 하위 분류 포함으로 서비스를 호출한다")
    void passesIncludeChildren() {
        given(categoryService.getCategoriesByIds(List.of(10L), true)).willReturn(List.of(
                new CategoryInternalResponse(10L, "ENG", "엔진", null),
                new CategoryInternalResponse(20L, "ENG-FLT", "필터", 10L)));

        MvcTestResult result = get("?categoryIds=10&includeChildren=true");

        assertThat(result).hasStatusOk();
        verify(categoryService).getCategoriesByIds(List.of(10L), true);
        assertThat(result).bodyJson().extractingPath("$.data[*].id").asArray().containsExactly(10, 20);
    }

    @Test
    @DisplayName("categoryIds가 없으면 400이고 서비스를 호출하지 않는다")
    void rejectsMissingCategoryIds() {
        MvcTestResult result = get("");

        assertInvalidFields(result, "categoryIds");
        verify(categoryService, never()).getCategoriesByIds(any(), anyBoolean());
    }

    @Test
    @DisplayName("양수가 아닌 ID는 해당 위치로 400이다")
    void rejectsNonPositiveIds() {
        MvcTestResult result = get("?categoryIds=1&categoryIds=0");

        assertInvalidFields(result, "categoryIds[1]");
        verify(categoryService, never()).getCategoriesByIds(any(), anyBoolean());
    }
}
