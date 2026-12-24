package com.preber.erpitem.category.api.controller;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.category.api.dto.request.CategoryIdsRequest;
import com.preber.erpitem.category.api.dto.response.CategoryInternalResponse;
import com.preber.erpitem.category.application.service.CategoryService;
import com.preber.erpitem.global.security.AllRoles;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 다른 서비스가 호출하는 분류 내부 API. Gateway로 외부에 열지 않는다.
 * 호출 서비스가 요청 사용자의 토큰을 전달하므로 모든 역할에 열고, 명세에 없는 역할만 막는다.
 */
@Tag(name = "분류 (내부)", description = "서비스 간 분류 조회 API")
@ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 토큰 없음, 만료, 위조")
@ApiResponse(responseCode = "403", description = "ACCESS_DENIED: 허용 권한에 없는 역할")
@RestController
@RequestMapping("/internal/v1/categories")
@RequiredArgsConstructor
public class CategoryInternalController {

    private final CategoryService categoryService;

    @Operation(
            summary = "분류 ID 목록 조회",
            description = """
                    - 호출 서비스: Procurement (공급사 담당 분류 검증과 이름 조회), Inventory (부품 선택 목록의 분류 조건 검증과 대분류 아래 분류 조회)
                    - 인증: 호출 서비스가 전달한 사용자 액세스 토큰
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF
                    - 찾은 분류만 계층과 관계없이 요청한 ID 순서로 반환한다. 없는 ID는 결과에서 빠지고 오류로 만들지 않는다
                    - 중복 ID는 한 번만 담는다
                    - parentCategoryId가 null인 분류가 대분류다
                    - includeChildren=true면 요청한 분류 다음에 바로 아래 하위 분류를 ID 순서로 붙인다. 요청에 이미 있는 분류는 다시 담지 않는다
                    """
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "400",
            description = "INVALID_INPUT_VALUE: ID 목록 누락, 양수가 아닌 ID"
    )
    @AllRoles
    @GetMapping
    public ErpResponse<List<CategoryInternalResponse>> getCategories(
            @ParameterObject @Valid @ModelAttribute CategoryIdsRequest request) {
        return ErpResponse.ok(categoryService.getCategoriesByIds(request.categoryIds(), Boolean.TRUE.equals(request.includeChildren())));
    }
}
