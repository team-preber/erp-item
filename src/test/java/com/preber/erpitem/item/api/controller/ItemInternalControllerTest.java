package com.preber.erpitem.item.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.preber.erpcommon.security.autoconfigure.ErpSecurityAutoConfiguration;
import com.preber.erpcommon.security.testfixture.TestTokenFactory;
import com.preber.erpcommon.web.autoconfigure.ErpCommonWebAutoConfiguration;
import com.preber.erpitem.item.api.dto.response.ItemInternalResponse;
import com.preber.erpitem.item.application.service.ItemService;
import com.preber.erpitem.item.domain.model.ItemUnit;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 부품 내부 API(일괄 조회)의 요청 바인딩, 입력 검증과 응답 형식을 검증한다.
 * 역할별 접근과 인증은 {@link ItemInternalControllerAuthorizationTest}에서 확인한다.
 */
@WebMvcTest(ItemInternalController.class)
@ImportAutoConfiguration({ErpCommonWebAutoConfiguration.class, ErpSecurityAutoConfiguration.class})
class ItemInternalControllerTest {

    private static final TestTokenFactory TOKENS = TestTokenFactory.fromTestKeys();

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
