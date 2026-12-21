package com.preber.erpitem.category.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

import com.preber.erpcommon.security.autoconfigure.ErpSecurityAutoConfiguration;
import com.preber.erpcommon.security.testfixture.TestTokenFactory;
import com.preber.erpcommon.web.autoconfigure.ErpCommonWebAutoConfiguration;
import com.preber.erpitem.category.application.service.CategoryService;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 분류 API의 역할별 접근을 검증한다.
 * 토큰 자체의 검증(위조, 만료, iss, aud)은 서비스 설정이 같으므로 ItemControllerAuthorizationTest에서 한 번만 확인한다.
 */
@WebMvcTest(CategoryController.class)
@ImportAutoConfiguration({ErpCommonWebAutoConfiguration.class, ErpSecurityAutoConfiguration.class})
class CategoryControllerAuthorizationTest {

    private static final TestTokenFactory TOKENS = TestTokenFactory.fromTestKeys();

    private static final Set<String> ALL =
            Set.of("ADMIN", "HQ_MANAGER", "HQ_STAFF", "BRANCH_MANAGER", "BRANCH_STAFF");
    private static final Set<String> MANAGER = Set.of("ADMIN", "HQ_MANAGER");

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private CategoryService categoryService;

    /** 명세의 API별 허용 권한. 요청 본문은 검증을 통과하는 값이라 권한 검사 결과만 응답에 드러난다. */
    private record Endpoint(String name, HttpMethod method, String uri, String body, Set<String> allowedRoles) {

        @Override
        public String toString() {
            return name;
        }
    }

    private static final Endpoint[] ENDPOINTS = {
            new Endpoint("CT-01 분류 목록 조회", HttpMethod.GET, "/api/v1/categories", null, ALL),
            new Endpoint("CT-02 분류 상세 조회", HttpMethod.GET, "/api/v1/categories/1", null, ALL),
            new Endpoint("CT-03 분류 등록", HttpMethod.POST, "/api/v1/categories",
                    "{\"code\": \"ENG-LUBE\", \"name\": \"윤활계통\", \"parentCategoryId\": 1}", MANAGER),
            new Endpoint("CT-04 분류 수정", HttpMethod.PUT, "/api/v1/categories/2",
                    "{\"name\": \"윤활계통\", \"parentCategoryId\": 1}", MANAGER),
    };

    static Stream<Arguments> endpointsAndRoles() {
        return Arrays.stream(ENDPOINTS).flatMap(endpoint -> ALL.stream().sorted()
                .map(role -> Arguments.of(endpoint, role, endpoint.allowedRoles().contains(role))));
    }

    private MvcTestResult call(Endpoint endpoint, String token) {
        var request = mvc.method(endpoint.method()).uri(endpoint.uri());
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (endpoint.body() != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(endpoint.body());
        }
        return request.exchange();
    }

    @ParameterizedTest(name = "{0} / {1} / 허용 {2}")
    @MethodSource("endpointsAndRoles")
    @DisplayName("허용 권한에 있는 역할은 성공하고, 없는 역할은 403 ACCESS_DENIED이며 서비스를 호출하지 않는다")
    void allowsOnlySpecifiedRoles(Endpoint endpoint, String role, boolean allowed) {
        MvcTestResult result = call(endpoint, TOKENS.validToken(role));

        if (allowed) {
            assertThat(result.getResponse().getStatus()).isIn(200, 201);
            return;
        }
        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("ACCESS_DENIED");
        verifyNoInteractions(categoryService);
    }

    @Test
    @DisplayName("토큰 없이 쓰기 API를 호출하면 401이고 서비스를 호출하지 않는다")
    void rejectsMissingToken() {
        MvcTestResult result = call(ENDPOINTS[2], null);

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHORIZED");
        verifyNoInteractions(categoryService);
    }
}
