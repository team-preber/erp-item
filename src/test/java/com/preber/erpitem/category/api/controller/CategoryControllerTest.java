package com.preber.erpitem.category.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.preber.erpcommon.security.autoconfigure.ErpSecurityAutoConfiguration;
import com.preber.erpcommon.security.testfixture.TestTokenFactory;
import com.preber.erpcommon.web.autoconfigure.ErpCommonWebAutoConfiguration;
import com.preber.erpitem.category.api.dto.request.CategoryCreateRequest;
import com.preber.erpitem.category.api.dto.request.CategoryUpdateRequest;
import com.preber.erpitem.category.api.dto.response.CategoryResponse;
import com.preber.erpitem.category.api.dto.response.CategorySummaryResponse;
import com.preber.erpitem.category.application.service.CategoryService;
import com.preber.erpitem.category.exception.CategoryErrorCode;
import com.preber.erpitem.category.exception.CategoryException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 분류 API의 요청 바인딩, 입력 검증, 응답 형식과 오류 변환을 검증한다.
 * 역할별 접근은 CategoryControllerAuthorizationTest가 맡고, 여기서는 모든 API를 허용하는 ADMIN 토큰으로 요청한다.
 * 깨진 JSON, 415, 405처럼 공통 예외 처리로 같은 응답이 나오는 경우는 ItemControllerTest에서 한 번만 확인한다.
 */
@WebMvcTest(CategoryController.class)
@ImportAutoConfiguration({ErpCommonWebAutoConfiguration.class, ErpSecurityAutoConfiguration.class})
class CategoryControllerTest {

    private static final String ADMIN_TOKEN = TestTokenFactory.fromTestKeys().validToken("ADMIN");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private CategoryService categoryService;

    private static MockMvcRequestBuilder authorized(MockMvcRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN);
    }

    private MvcTestResult postJson(String uri, String body) {
        return authorized(mvc.post().uri(uri)).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult putJson(String uri, String body) {
        return authorized(mvc.put().uri(uri)).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private static void assertError(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
        assertThat(result).bodyJson().doesNotHavePath("$.data");
    }

    private static void assertInvalidFields(MvcTestResult result, String... fields) {
        assertError(result, HttpStatus.BAD_REQUEST, "INVALID_INPUT_VALUE");
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder((Object[]) fields);
    }

    @Nested
    @DisplayName("분류 목록 조회")
    class GetCategories {

        @Test
        @DisplayName("상위 분류를 생략하면 null로 넘기고 목록을 배열로 반환한다")
        void returnsTopLevelList() {
            given(categoryService.getCategories(null)).willReturn(List.of(
                    new CategorySummaryResponse(1L, "엔진", null, true),
                    new CategorySummaryResponse(2L, "브레이크", null, false)));

            MvcTestResult result = authorized(mvc.get().uri("/api/v1/categories")).exchange();

            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.data[*].id").asArray().containsExactly(1, 2);
            assertThat(result).bodyJson().extractingPath("$.data[0].hasChildren").isEqualTo(true);
            assertThat(result).bodyJson().extractingPath("$.data[0].parentCategoryId").isNull();
        }

        @Test
        @DisplayName("상위 분류 ID를 넘기면 그 하위 분류를 조회한다")
        void passesParentCategoryId() {
            given(categoryService.getCategories(1L)).willReturn(List.of());

            MvcTestResult result = authorized(mvc.get().uri("/api/v1/categories").param("parentCategoryId", "1"))
                    .exchange();

            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.data").asArray().isEmpty();
            verify(categoryService).getCategories(1L);
        }

        @Test
        @DisplayName("상위 분류 ID가 양수가 아니거나 숫자가 아니면 400이고 서비스를 호출하지 않는다")
        void rejectsInvalidParentCategoryId() {
            MvcTestResult zero = authorized(mvc.get().uri("/api/v1/categories").param("parentCategoryId", "0"))
                    .exchange();
            MvcTestResult text = authorized(mvc.get().uri("/api/v1/categories").param("parentCategoryId", "abc"))
                    .exchange();

            assertError(zero, HttpStatus.BAD_REQUEST, "INVALID_INPUT_VALUE");
            assertError(text, HttpStatus.BAD_REQUEST, "INVALID_INPUT_VALUE");
            verify(categoryService, never()).getCategories(any());
        }

        @Test
        @DisplayName("없는 상위 분류면 404와 CATEGORY_NOT_FOUND다")
        void returnsNotFound() {
            given(categoryService.getCategories(99L))
                    .willThrow(new CategoryException(CategoryErrorCode.CATEGORY_NOT_FOUND));

            MvcTestResult result = authorized(mvc.get().uri("/api/v1/categories").param("parentCategoryId", "99"))
                    .exchange();

            assertError(result, HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND");
        }
    }

    @Nested
    @DisplayName("분류 상세 조회")
    class GetCategory {

        @Test
        @DisplayName("분류 상세를 코드와 함께 200으로 반환한다")
        void returnsCategory() {
            given(categoryService.getCategory(12L)).willReturn(new CategoryResponse(12L, "ENG-LUBE", "윤활계통", 1L, false));

            MvcTestResult result = authorized(mvc.get().uri("/api/v1/categories/{categoryId}", 12)).exchange();

            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.data.code").isEqualTo("ENG-LUBE");
            assertThat(result).bodyJson().extractingPath("$.data.parentCategoryId").isEqualTo(1);
            assertThat(result).bodyJson().extractingPath("$.data.hasChildren").isEqualTo(false);
        }

        @Test
        @DisplayName("분류 ID가 숫자가 아니면 400이다")
        void rejectsNonNumericId() {
            MvcTestResult result = authorized(mvc.get().uri("/api/v1/categories/{categoryId}", "abc")).exchange();

            assertError(result, HttpStatus.BAD_REQUEST, "INVALID_INPUT_VALUE");
            verify(categoryService, never()).getCategory(anyLong());
        }
    }

    @Nested
    @DisplayName("분류 등록")
    class CreateCategory {

        private static final String VALID_BODY = """
                {"code": "ENG-LUBE", "name": "윤활계통", "parentCategoryId": 1}
                """;

        @Test
        @DisplayName("등록하면 201과 등록한 분류를 반환한다")
        void createsCategory() {
            given(categoryService.createCategory(any())).willReturn(new CategoryResponse(12L, "ENG-LUBE", "윤활계통", 1L, false));

            MvcTestResult result = postJson("/api/v1/categories", VALID_BODY);

            verify(categoryService).createCategory(new CategoryCreateRequest("ENG-LUBE", "윤활계통", 1L));
            assertThat(result).hasStatus(HttpStatus.CREATED);
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(201);
            assertThat(result).bodyJson().extractingPath("$.data.id").isEqualTo(12);
        }

        @Test
        @DisplayName("입력 값이 규칙에 맞지 않으면 400과 잘못된 필드 목록을 반환하고 서비스를 호출하지 않는다")
        void rejectsInvalidFields() {
            MvcTestResult result = postJson("/api/v1/categories",
                    "{\"code\": \"\", \"name\": \"" + "가".repeat(101) + "\", \"parentCategoryId\": 0}");

            assertInvalidFields(result, "code", "name", "parentCategoryId");
            verify(categoryService, never()).createCategory(any());
        }

        @Test
        @DisplayName("이미 있는 분류 코드면 409와 CATEGORY_CODE_DUPLICATE다")
        void returnsConflict() {
            given(categoryService.createCategory(any()))
                    .willThrow(new CategoryException(CategoryErrorCode.CATEGORY_CODE_DUPLICATE));

            assertError(postJson("/api/v1/categories", VALID_BODY), HttpStatus.CONFLICT, "CATEGORY_CODE_DUPLICATE");
        }

        @Test
        @DisplayName("중분류를 상위 분류로 지정하면 400과 CATEGORY_DEPTH_EXCEEDED다")
        void returnsDepthExceeded() {
            given(categoryService.createCategory(any()))
                    .willThrow(new CategoryException(CategoryErrorCode.CATEGORY_DEPTH_EXCEEDED));

            assertError(postJson("/api/v1/categories", VALID_BODY), HttpStatus.BAD_REQUEST, "CATEGORY_DEPTH_EXCEEDED");
        }
    }

    @Nested
    @DisplayName("분류 수정")
    class UpdateCategory {

        @Test
        @DisplayName("상위 분류를 생략하면 null로 넘기고 200과 수정한 분류를 반환한다")
        void updatesToTopLevel() {
            given(categoryService.updateCategory(eq(12L), any()))
                    .willReturn(new CategoryResponse(12L, "ENG-LUBE", "윤활계통", null, false));

            MvcTestResult result = putJson("/api/v1/categories/12", "{\"name\": \"윤활계통\"}");

            verify(categoryService).updateCategory(12L, new CategoryUpdateRequest("윤활계통", null));
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.data.parentCategoryId").isNull();
        }

        @Test
        @DisplayName("이름이 비어 있으면 400이고 서비스를 호출하지 않는다")
        void rejectsBlankName() {
            MvcTestResult result = putJson("/api/v1/categories/12", "{\"name\": \" \", \"parentCategoryId\": 1}");

            assertInvalidFields(result, "name");
            verify(categoryService, never()).updateCategory(anyLong(), any());
        }

        @Test
        @DisplayName("부품이 달린 분류를 옮기면 409와 CATEGORY_IN_USE다")
        void returnsInUse() {
            given(categoryService.updateCategory(eq(12L), any()))
                    .willThrow(new CategoryException(CategoryErrorCode.CATEGORY_IN_USE));

            MvcTestResult result = putJson("/api/v1/categories/12", "{\"name\": \"윤활계통\", \"parentCategoryId\": 2}");

            assertError(result, HttpStatus.CONFLICT, "CATEGORY_IN_USE");
        }

        @Test
        @DisplayName("없는 분류면 404와 CATEGORY_NOT_FOUND다")
        void returnsNotFound() {
            given(categoryService.updateCategory(eq(99L), any()))
                    .willThrow(new CategoryException(CategoryErrorCode.CATEGORY_NOT_FOUND));

            MvcTestResult result = putJson("/api/v1/categories/99", "{\"name\": \"윤활계통\"}");

            assertError(result, HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND");
        }
    }
}
