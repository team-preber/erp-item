package com.preber.erpitem.item.api.controller;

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
import com.preber.erpcommon.web.response.PageResponse;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.api.dto.request.ItemSearchRequest;
import com.preber.erpitem.item.api.dto.request.ItemStatusUpdateRequest;
import com.preber.erpitem.item.api.dto.request.ItemUpdateRequest;
import com.preber.erpitem.item.api.dto.response.ItemResponse;
import com.preber.erpitem.item.api.dto.response.ItemSummaryResponse;
import com.preber.erpitem.item.application.service.ItemService;
import com.preber.erpitem.item.domain.model.ItemUnit;
import com.preber.erpitem.item.exception.ItemErrorCode;
import com.preber.erpitem.item.exception.ItemException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 부품 API의 요청 바인딩, 입력 검증, 응답 형식과 오류 변환을 검증한다.
 * 역할별 접근은 ItemControllerAuthorizationTest가 맡고, 여기서는 모든 API를 허용하는 ADMIN 토큰으로 요청한다.
 */
@WebMvcTest(ItemController.class)
@ImportAutoConfiguration({ErpCommonWebAutoConfiguration.class, ErpSecurityAutoConfiguration.class})
class ItemControllerTest {

    private static final String ADMIN_TOKEN = TestTokenFactory.fromTestKeys().validToken("ADMIN");
    private static final Instant CREATED_AT = Instant.parse("2026-12-10T05:30:00Z");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ItemService itemService;

    private static ItemSummaryResponse summary(boolean active) {
        return new ItemSummaryResponse(100L, "EN-FLT-001", "오일필터", 11L, List.of("엔진", "필터"),
                ItemUnit.EA, 10, 3_000, active, CREATED_AT, CREATED_AT);
    }

    private static ItemResponse detail() {
        return new ItemResponse(100L, "EN-FLT-001", "오일필터", 11L, List.of("엔진", "필터"), "교체 주기 1만km",
                ItemUnit.EA, 10, 3_000, true, CREATED_AT, CREATED_AT);
    }

    private static MockMvcRequestBuilder authorized(MockMvcRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + ADMIN_TOKEN);
    }

    private MvcTestResult get(String uri, Object... uriVariables) {
        return authorized(mvc.get().uri(uri, uriVariables)).exchange();
    }

    private MvcTestResult postJson(String uri, String body) {
        return authorized(mvc.post().uri(uri)).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult putJson(String uri, String body) {
        return authorized(mvc.put().uri(uri)).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult patchJson(String uri, String body) {
        return authorized(mvc.patch().uri(uri)).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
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
    @DisplayName("부품 목록 조회")
    class GetItems {

        @Test
        @DisplayName("검색 조건을 요청 객체로 바인딩하고 페이지 응답을 200으로 반환한다")
        void bindsConditionsAndReturnsPage() {
            given(itemService.getItems(any())).willReturn(
                    PageResponse.from(new PageImpl<>(List.of(summary(true)), PageRequest.of(1, 20), 21)));

            MvcTestResult result = authorized(mvc.get().uri("/api/v1/items")
                    .param("keyword", "필터")
                    .param("rootCategoryId", "1")
                    .param("categoryId", "11")
                    .param("active", "true")
                    .param("unit", "EA")
                    .param("page", "1")
                    .param("size", "20")
                    .param("sort", "unitPrice,desc"))
                    .exchange();

            ArgumentCaptor<ItemSearchRequest> request = ArgumentCaptor.forClass(ItemSearchRequest.class);
            verify(itemService).getItems(request.capture());
            assertThat(request.getValue()).isEqualTo(
                    new ItemSearchRequest("필터", 1L, 11L, true, ItemUnit.EA, 1, 20, "unitPrice,desc"));

            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(200);
            assertThat(result).bodyJson().extractingPath("$.data.content[0].sku").isEqualTo("EN-FLT-001");
            assertThat(result).bodyJson().extractingPath("$.data.content[0].categoryPath").asArray()
                    .containsExactly("엔진", "필터");
            assertThat(result).bodyJson().extractingPath("$.data.page").isEqualTo(1);
            assertThat(result).bodyJson().extractingPath("$.data.size").isEqualTo(20);
            assertThat(result).bodyJson().extractingPath("$.data.totalElements").isEqualTo(21);
            assertThat(result).bodyJson().extractingPath("$.data.totalPages").isEqualTo(2);
            assertThat(result).bodyJson().extractingPath("$.data.hasNext").isEqualTo(false);
        }

        @Test
        @DisplayName("페이지 크기가 50을 넘거나 페이지 번호가 음수면 400이고 서비스를 호출하지 않는다")
        void rejectsInvalidPaging() {
            MvcTestResult result = authorized(mvc.get().uri("/api/v1/items").param("size", "51").param("page", "-1"))
                    .exchange();

            assertInvalidFields(result, "size", "page");
            verify(itemService, never()).getItems(any());
        }

        @Test
        @DisplayName("없는 단위로 거르면 400이다")
        void rejectsUnknownUnit() {
            MvcTestResult result = authorized(mvc.get().uri("/api/v1/items").param("unit", "XX")).exchange();

            assertInvalidFields(result, "unit");
            verify(itemService, never()).getItems(any());
        }

        @Test
        @DisplayName("서비스의 검색 조건 오류는 오류 코드의 상태와 코드, 메시지로 응답하고 errors는 생략한다")
        void returnsBusinessError() {
            given(itemService.getItems(any()))
                    .willThrow(new ItemException(ItemErrorCode.ITEM_SEARCH_CATEGORY_MISMATCH));

            MvcTestResult result = authorized(mvc.get().uri("/api/v1/items")
                    .param("rootCategoryId", "2").param("categoryId", "11")).exchange();

            assertError(result, HttpStatus.BAD_REQUEST, "ITEM_SEARCH_CATEGORY_MISMATCH");
            assertThat(result).bodyJson().extractingPath("$.message")
                    .isEqualTo(ItemErrorCode.ITEM_SEARCH_CATEGORY_MISMATCH.getMessage());
            assertThat(result).bodyJson().doesNotHavePath("$.errors");
        }
    }

    @Nested
    @DisplayName("부품 상세 조회")
    class GetItem {

        @Test
        @DisplayName("부품 상세를 200으로 반환한다")
        void returnsItem() {
            given(itemService.getItem(100L)).willReturn(detail());

            MvcTestResult result = get("/api/v1/items/{itemId}", 100);

            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.data.id").isEqualTo(100);
            assertThat(result).bodyJson().extractingPath("$.data.description").isEqualTo("교체 주기 1만km");
            assertThat(result).bodyJson().extractingPath("$.data.unit").isEqualTo("EA");
            assertThat(result).bodyJson().extractingPath("$.data.active").isEqualTo(true);
            assertThat(result).bodyJson().doesNotHavePath("$.code");
        }

        @Test
        @DisplayName("부품 ID가 숫자가 아니면 400이다")
        void rejectsNonNumericId() {
            MvcTestResult result = get("/api/v1/items/{itemId}", "abc");

            assertError(result, HttpStatus.BAD_REQUEST, "INVALID_INPUT_VALUE");
            verify(itemService, never()).getItem(anyLong());
        }

        @Test
        @DisplayName("없는 부품이면 404와 ITEM_NOT_FOUND다")
        void returnsNotFound() {
            given(itemService.getItem(999L)).willThrow(new ItemException(ItemErrorCode.ITEM_NOT_FOUND));

            assertError(get("/api/v1/items/{itemId}", 999), HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND");
        }
    }

    @Nested
    @DisplayName("부품 등록")
    class CreateItem {

        private static final String VALID_BODY = """
                {"sku": "EN-FLT-001", "name": "  오일필터  ", "categoryId": 11, "description": "교체 주기 1만km",
                 "unit": "EA", "safetyQuantity": 10, "unitPrice": 3000}
                """;

        @Test
        @DisplayName("등록하면 201과 등록한 부품을 반환하고 부품명은 앞뒤 공백을 지워 넘긴다")
        void createsItem() {
            given(itemService.createItem(any())).willReturn(summary(true));

            MvcTestResult result = postJson("/api/v1/items", VALID_BODY);

            ArgumentCaptor<ItemCreateRequest> request = ArgumentCaptor.forClass(ItemCreateRequest.class);
            verify(itemService).createItem(request.capture());
            assertThat(request.getValue()).isEqualTo(
                    new ItemCreateRequest("EN-FLT-001", "오일필터", 11L, "교체 주기 1만km", ItemUnit.EA, 10L, 3_000L));

            assertThat(result).hasStatus(HttpStatus.CREATED);
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(201);
            assertThat(result).bodyJson().extractingPath("$.data.id").isEqualTo(100);
        }

        @Test
        @DisplayName("입력 값이 규칙에 맞지 않으면 400과 잘못된 필드 목록을 반환하고 서비스를 호출하지 않는다")
        void rejectsInvalidFields() {
            MvcTestResult result = postJson("/api/v1/items", """
                    {"sku": "en-flt-001", "name": "   ", "categoryId": 0, "description": null,
                     "unit": null, "safetyQuantity": -1, "unitPrice": 100000000000000000}
                    """);

            assertInvalidFields(result, "sku", "name", "categoryId", "unit", "safetyQuantity", "unitPrice");
            verify(itemService, never()).createItem(any());
        }

        @Test
        @DisplayName("필수 값이 없으면 400이다")
        void rejectsMissingFields() {
            MvcTestResult result = postJson("/api/v1/items", "{}");

            assertInvalidFields(result, "sku", "name", "categoryId", "unit", "safetyQuantity", "unitPrice");
        }

        @Test
        @DisplayName("없는 단위 값이나 깨진 JSON이면 400이다")
        void rejectsUnreadableBody() {
            MvcTestResult unknownUnit = postJson("/api/v1/items", VALID_BODY.replace("\"EA\"", "\"XX\""));
            MvcTestResult brokenJson = postJson("/api/v1/items", "{\"sku\": ");

            assertError(unknownUnit, HttpStatus.BAD_REQUEST, "INVALID_INPUT_VALUE");
            assertError(brokenJson, HttpStatus.BAD_REQUEST, "INVALID_INPUT_VALUE");
            verify(itemService, never()).createItem(any());
        }

        @Test
        @DisplayName("JSON이 아닌 요청 형식이면 415다")
        void rejectsUnsupportedMediaType() {
            MvcTestResult result = authorized(mvc.post().uri("/api/v1/items"))
                    .contentType(MediaType.TEXT_PLAIN).content("sku=EN-FLT-001").exchange();

            assertError(result, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE");
        }

        @Test
        @DisplayName("이미 있는 부품 코드면 409와 ITEM_SKU_DUPLICATE다")
        void returnsConflict() {
            given(itemService.createItem(any())).willThrow(new ItemException(ItemErrorCode.ITEM_SKU_DUPLICATE));

            assertError(postJson("/api/v1/items", VALID_BODY), HttpStatus.CONFLICT, "ITEM_SKU_DUPLICATE");
        }
    }

    @Nested
    @DisplayName("부품 수정")
    class UpdateItem {

        private static final String VALID_BODY = """
                {"name": "엔진오일", "categoryId": 12, "description": null,
                 "unit": "L", "safetyQuantity": 30, "unitPrice": 12000}
                """;

        @Test
        @DisplayName("수정하면 200과 수정한 부품을 반환한다")
        void updatesItem() {
            given(itemService.updateItem(eq(100L), any())).willReturn(summary(true));

            MvcTestResult result = putJson("/api/v1/items/100", VALID_BODY);

            verify(itemService).updateItem(100L, new ItemUpdateRequest("엔진오일", 12L, null, ItemUnit.L, 30L, 12_000L));
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.data.id").isEqualTo(100);
        }

        @Test
        @DisplayName("입력 값이 규칙에 맞지 않으면 400이고 서비스를 호출하지 않는다")
        void rejectsInvalidFields() {
            MvcTestResult result = putJson("/api/v1/items/100", """
                    {"name": "", "categoryId": null, "unit": "L", "safetyQuantity": 0, "unitPrice": -1}
                    """);

            assertInvalidFields(result, "name", "categoryId", "unitPrice");
            verify(itemService, never()).updateItem(anyLong(), any());
        }

        @Test
        @DisplayName("하위 분류가 있는 대분류로 옮기면 400과 ITEM_CATEGORY_NOT_LEAF다")
        void returnsBusinessError() {
            given(itemService.updateItem(eq(100L), any()))
                    .willThrow(new ItemException(ItemErrorCode.ITEM_CATEGORY_NOT_LEAF));

            assertError(putJson("/api/v1/items/100", VALID_BODY), HttpStatus.BAD_REQUEST, "ITEM_CATEGORY_NOT_LEAF");
        }
    }

    @Nested
    @DisplayName("부품 활성 상태 변경")
    class ChangeItemStatus {

        @Test
        @DisplayName("활성 상태를 바꾸면 200과 바뀐 부품을 반환한다")
        void changesStatus() {
            given(itemService.changeItemStatus(100L, new ItemStatusUpdateRequest(false))).willReturn(summary(false));

            MvcTestResult result = patchJson("/api/v1/items/100/status", "{\"active\": false}");

            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.data.active").isEqualTo(false);
        }

        @Test
        @DisplayName("활성 여부가 없으면 400이다")
        void rejectsMissingActive() {
            MvcTestResult result = patchJson("/api/v1/items/100/status", "{}");

            assertInvalidFields(result, "active");
            verify(itemService, never()).changeItemStatus(anyLong(), any());
        }

        @Test
        @DisplayName("지원하지 않는 메서드로 요청하면 405다")
        void rejectsUnsupportedMethod() {
            MvcTestResult result = authorized(mvc.delete().uri("/api/v1/items/100/status")).exchange();

            assertError(result, HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");
        }
    }
}
