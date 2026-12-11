package com.preber.erpitem.category.api.controller;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.category.api.dto.request.CategoryCreateRequest;
import com.preber.erpitem.category.api.dto.request.CategoryUpdateRequest;
import com.preber.erpitem.category.api.dto.response.CategoryResponse;
import com.preber.erpitem.category.api.dto.response.CategorySummaryResponse;
import com.preber.erpitem.category.application.service.CategoryService;
import com.preber.erpitem.global.security.AllRoles;
import com.preber.erpitem.global.security.ManagerRoles;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "분류", description = "부품 분류(대분류, 중분류) 관리 API")
@ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 토큰 없음, 만료, 위조")
@ApiResponse(responseCode = "403", description = "ACCESS_DENIED: 허용 권한에 없는 역할")
@RestController
@RequestMapping("/api/v1/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @Operation(
            summary = "분류 목록 조회",
            description = """
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF
                    - 상위 분류 ID를 생략하면 대분류를 조회한다
                    - 상위 분류 ID를 지정하면 직계 하위 분류를 조회한다
                    - 하위 분류가 없으면 빈 배열을 반환한다
                    """
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "400",
            description = "INVALID_INPUT_VALUE: 상위 분류 ID가 양수가 아니거나 숫자가 아님"
    )
    @ApiResponse(
            responseCode = "404",
            description = "CATEGORY_NOT_FOUND: 상위 분류 없음"
    )
    @AllRoles
    @GetMapping
    public ErpResponse<List<CategorySummaryResponse>> getCategories(
            @Parameter(description = "상위 분류 ID (생략 시 대분류 조회)", example = "1")
            @RequestParam(required = false) @Positive Long parentCategoryId) {
        return ErpResponse.ok(categoryService.getCategories(parentCategoryId));
    }

    @Operation(
            summary = "분류 상세 조회",
            description = "허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF"
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "400",
            description = "INVALID_INPUT_VALUE: 분류 ID가 숫자가 아님"
    )
    @ApiResponse(
            responseCode = "404",
            description = "CATEGORY_NOT_FOUND: 분류 없음"
    )
    @AllRoles
    @GetMapping("/{categoryId}")
    public ErpResponse<CategoryResponse> getCategory(
            @Parameter(description = "분류 ID", example = "1")
            @PathVariable Long categoryId) {
        return ErpResponse.ok(categoryService.getCategory(categoryId));
    }

    @Operation(
            summary = "분류 등록",
            description = """
                    - 허용 권한: ADMIN, HQ_MANAGER
                    - 분류는 대분류와 중분류의 2단계로 구성한다
                    - 상위 분류 ID를 생략하거나 null로 지정하면 대분류로 등록한다
                    - 상위 분류 ID에는 대분류만 지정할 수 있다
                    - 부품이 등록된 대분류 아래에는 중분류를 등록할 수 없다
                    """
    )
    @ApiResponse(responseCode = "201", description = "등록 성공")
    @ApiResponse(
            responseCode = "400",
            description = """
                    - INVALID_INPUT_VALUE: 잘못된 입력 값
                    - CATEGORY_DEPTH_EXCEEDED: 중분류를 상위 분류로 지정
                    """
    )
    @ApiResponse(
            responseCode = "404",
            description = "CATEGORY_NOT_FOUND: 상위 분류 없음"
    )
    @ApiResponse(
            responseCode = "409",
            description = """
                    - CATEGORY_CODE_DUPLICATE: 분류 코드 중복
                    - CATEGORY_IN_USE: 부품이 등록된 분류를 상위 분류로 지정
                    """
    )
    @ManagerRoles
    @PostMapping
    public ErpResponse<CategoryResponse> createCategory(@RequestBody @Valid CategoryCreateRequest request) {
        return ErpResponse.created(categoryService.createCategory(request));
    }

    @Operation(
            summary = "분류 수정",
            description = """
                    - 허용 권한: ADMIN, HQ_MANAGER
                    - 분류 코드는 수정할 수 없다
                    - 상위 분류 ID를 생략하거나 null로 지정하면 대분류가 된다
                    - 중분류가 있는 대분류는 다른 분류 아래로 옮길 수 없다
                    - 부품이 등록된 분류는 상위 분류를 바꿀 수 없다
                    """
    )
    @ApiResponse(responseCode = "200", description = "수정 성공")
    @ApiResponse(
            responseCode = "400",
            description = """
                    - INVALID_INPUT_VALUE: 잘못된 입력 값
                    - CATEGORY_CYCLE: 자기 자신을 상위 분류로 지정
                    - CATEGORY_DEPTH_EXCEEDED: 중분류가 있는 분류를 이동하거나 중분류를 상위 분류로 지정
                    """
    )
    @ApiResponse(
            responseCode = "404",
            description = "CATEGORY_NOT_FOUND: 분류 또는 상위 분류 없음"
    )
    @ApiResponse(
            responseCode = "409",
            description = """
                    - CATEGORY_IN_USE: 부품이 등록된 분류(하위 분류 포함)의 상위 분류 변경
                    - CATEGORY_IN_USE: 부품이 등록된 분류를 상위 분류로 지정
                    """
    )
    @ManagerRoles
    @PutMapping("/{categoryId}")
    public ErpResponse<CategoryResponse> updateCategory(
            @Parameter(description = "분류 ID", example = "1")
            @PathVariable Long categoryId,
            @RequestBody @Valid CategoryUpdateRequest request) {
        return ErpResponse.ok(categoryService.updateCategory(categoryId, request));
    }
}
