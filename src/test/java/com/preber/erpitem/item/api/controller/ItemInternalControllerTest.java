package com.preber.erpitem.item.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.preber.erpcommon.security.autoconfigure.ErpSecurityAutoConfiguration;
import com.preber.erpcommon.security.testfixture.TestTokenFactory;
import com.preber.erpcommon.web.autoconfigure.ErpCommonWebAutoConfiguration;
import com.preber.erpitem.item.api.dto.request.ItemInternalSearchRequest;
import com.preber.erpitem.item.api.dto.response.ItemActiveCountInternalResponse;
import com.preber.erpitem.item.api.dto.response.ItemInternalResponse;
import com.preber.erpitem.item.api.dto.response.ItemInternalSearchResponse;
import com.preber.erpitem.item.application.service.ItemService;
import com.preber.erpitem.item.domain.model.ItemUnit;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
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
 * 부품 내부 API의 요청 바인딩, 입력 검증과 응답 형식을 검증한다.
 * 역할별 접근과 인증은 {@link ItemInternalControllerAuthorizationTest}에서 확인한다.
 */
@WebMvcTest(ItemInternalController.class)
@ImportAutoConfiguration({ErpCommonWebAutoConfiguration.class, ErpSecurityAutoConfiguration.class})
class ItemInternalControllerTest {

    private static final TestTokenFactory TOKENS = TestTokenFactory.fromTestKeys();
    private static final String SEARCH_URI = "/internal/v1/items";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private ItemService itemService;

    private MvcTestResult postBatch(String body) {
        return mvc.post().uri("/internal/v1/items/batch")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKENS.validToken("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    private static void assertInvalidFields(MvcTestResult result, String... fields) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(400);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("INVALID_INPUT_VALUE");
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder((Object[]) fields);
    }

    private static String bodyWithIds(int count) {
        String ids = LongStream.rangeClosed(1, count).mapToObj(Long::toString).collect(Collectors.joining(","));
        return "{\"itemIds\": [" + ids + "]}";
    }

    private MvcTestResult search(MockMvcRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKENS.validToken("ADMIN")).exchange();
    }

    static Stream<Arguments> invalidSearchParams() {
        return Stream.of(
                Arguments.of("keyword", "가".repeat(101)),
                Arguments.of("rootCategoryId", "0"),
                Arguments.of("categoryId", "-1"));
    }

    @Nested
    @DisplayName("부품 내부 검색")
    class SearchItems {

        @Test
        @DisplayName("검색 조건을 서비스에 넘기고 활성 부품 목록을 페이지 없이 200으로 반환한다")
        void searchesActiveItems() {
            ItemInternalSearchRequest request = new ItemInternalSearchRequest("필터", 10L, 12L);
            given(itemService.searchActiveItems(request)).willReturn(List.of(new ItemInternalSearchResponse(
                    214L, "FLT-214", "오일필터", 12L, List.of("엔진", "필터"), ItemUnit.EA, 10, 8400)));

            MvcTestResult result = search(mvc.get().uri(SEARCH_URI)
                    .param("keyword", "필터").param("rootCategoryId", "10").param("categoryId", "12"));

            assertThat(result).hasStatusOk();
            verify(itemService).searchActiveItems(request);
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(200);
            assertThat(result).bodyJson().extractingPath("$.data").asArray().hasSize(1);
            assertThat(result).bodyJson().extractingPath("$.data[0].id").isEqualTo(214);
            assertThat(result).bodyJson().extractingPath("$.data[0].sku").isEqualTo("FLT-214");
            assertThat(result).bodyJson().extractingPath("$.data[0].name").isEqualTo("오일필터");
            assertThat(result).bodyJson().extractingPath("$.data[0].categoryId").isEqualTo(12);
            assertThat(result).bodyJson().extractingPath("$.data[0].categoryPath").asArray()
                    .containsExactly("엔진", "필터");
            assertThat(result).bodyJson().extractingPath("$.data[0].unit").isEqualTo("EA");
            assertThat(result).bodyJson().extractingPath("$.data[0].safetyQuantity").isEqualTo(10);
            assertThat(result).bodyJson().extractingPath("$.data[0].unitPrice").isEqualTo(8400);
        }

        @Test
        @DisplayName("검색 조건이 없으면 모두 null인 조건으로 서비스에 넘긴다")
        void searchesWithoutConditions() {
            given(itemService.searchActiveItems(any())).willReturn(List.of());

            MvcTestResult result = search(mvc.get().uri(SEARCH_URI));

            assertThat(result).hasStatusOk();
            verify(itemService).searchActiveItems(new ItemInternalSearchRequest(null, null, null));
            assertThat(result).bodyJson().extractingPath("$.data").asArray().isEmpty();
        }

        @ParameterizedTest(name = "{0}={1}")
        @MethodSource("com.preber.erpitem.item.api.controller.ItemInternalControllerTest#invalidSearchParams")
        @DisplayName("검색 조건이 잘못되면 해당 필드로 400이고 서비스를 호출하지 않는다")
        void rejectsInvalidParams(String field, String value) {
            MvcTestResult result = search(mvc.get().uri(SEARCH_URI).param(field, value));

            assertInvalidFields(result, field);
            verify(itemService, never()).searchActiveItems(any());
        }
    }

    @Nested
    @DisplayName("부품 일괄 조회")
    class GetItemsByIds {

        @Test
        @DisplayName("본문의 itemIds를 요청 순서대로 서비스에 넘기고 찾은 부품 목록을 200으로 반환한다")
        void returnsItems() {
            ItemInternalResponse item = new ItemInternalResponse(214L, "HMC-EN-00214", "엔진오일 필터",
                    List.of("엔진", "윤활계통"), "8801234567890", ItemUnit.EA, 80, 8_400, false);
            given(itemService.getItemsByIds(List.of(214L, 215L))).willReturn(List.of(item));

            MvcTestResult result = postBatch("""
                    {"itemIds": [214, 215]}
                    """);

            assertThat(result).hasStatusOk();
            verify(itemService).getItemsByIds(List.of(214L, 215L));
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(200);
            assertThat(result).bodyJson().extractingPath("$.data").asArray().hasSize(1);
            assertThat(result).bodyJson().extractingPath("$.data[0].id").isEqualTo(214);
            assertThat(result).bodyJson().extractingPath("$.data[0].sku").isEqualTo("HMC-EN-00214");
            assertThat(result).bodyJson().extractingPath("$.data[0].name").isEqualTo("엔진오일 필터");
            assertThat(result).bodyJson().extractingPath("$.data[0].categoryPath").asArray()
                    .containsExactly("엔진", "윤활계통");
            assertThat(result).bodyJson().extractingPath("$.data[0].barcode").isEqualTo("8801234567890");
            assertThat(result).bodyJson().extractingPath("$.data[0].unit").isEqualTo("EA");
            assertThat(result).bodyJson().extractingPath("$.data[0].safetyQuantity").isEqualTo(80);
            assertThat(result).bodyJson().extractingPath("$.data[0].unitPrice").isEqualTo(8400);
            assertThat(result).bodyJson().extractingPath("$.data[0].active").isEqualTo(false);
        }

        @Test
        @DisplayName("ID 수에 상한이 없어 많은 ID도 그대로 서비스에 넘긴다")
        void acceptsManyIds() {
            given(itemService.getItemsByIds(any())).willReturn(List.of());

            MvcTestResult result = postBatch(bodyWithIds(20_000));

            assertThat(result).hasStatusOk();
            verify(itemService).getItemsByIds(LongStream.rangeClosed(1, 20_000).boxed().toList());
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {
                "{}",
                "{\"itemIds\": []}",
                "{\"itemIds\": null}"
        })
        @DisplayName("itemIds가 없거나 비어 있으면 400이고 서비스를 호출하지 않는다")
        void rejectsEmptyIds(String body) {
            MvcTestResult result = postBatch(body);

            assertInvalidFields(result, "itemIds");
            verify(itemService, never()).getItemsByIds(any());
        }

        @Test
        @DisplayName("양수가 아니거나 null인 ID가 있으면 해당 원소 위치로 400이다")
        void rejectsInvalidElements() {
            MvcTestResult result = postBatch("""
                    {"itemIds": [1, 0, null]}
                    """);

            assertInvalidFields(result, "itemIds[1]", "itemIds[2]");
            verify(itemService, never()).getItemsByIds(any());
        }
    }

    @Test
    @DisplayName("활성 부품 수를 200으로 반환한다")
    void countActiveItems() {
        given(itemService.countActiveItems()).willReturn(new ItemActiveCountInternalResponse(40));

        MvcTestResult result = search(mvc.get().uri("/internal/v1/items/active-count"));

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.data.activeCount").isEqualTo(40);
    }
}
