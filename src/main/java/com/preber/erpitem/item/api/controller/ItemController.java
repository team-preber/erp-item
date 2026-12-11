package com.preber.erpitem.item.api.controller;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpcommon.web.response.PageResponse;
import com.preber.erpitem.global.security.AllRoles;
import com.preber.erpitem.global.security.HqRoles;
import com.preber.erpitem.item.api.dto.request.ItemCreateRequest;
import com.preber.erpitem.item.api.dto.request.ItemSearchRequest;
import com.preber.erpitem.item.api.dto.request.ItemStatusUpdateRequest;
import com.preber.erpitem.item.api.dto.request.ItemUpdateRequest;
import com.preber.erpitem.item.api.dto.response.ItemResponse;
import com.preber.erpitem.item.api.dto.response.ItemSummaryResponse;
import com.preber.erpitem.item.application.service.ItemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "부품", description = "부품 마스터 관리 API")
@ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 토큰 없음, 만료, 위조")
@ApiResponse(responseCode = "403", description = "ACCESS_DENIED: 허용 권한에 없는 역할")
@RestController
@RequestMapping("/api/v1/items")
@RequiredArgsConstructor
public class ItemController {

    private final ItemService itemService;

    @Operation(
            summary = "부품 목록 조회",
            description = """
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF
                    - 모든 검색 조건은 생략할 수 있고 지정한 조건을 모두 만족하는 부품을 조회한다
                    - 대분류 ID와 분류 ID를 함께 지정하면 분류가 그 대분류에 속해야 하며 분류 기준으로 조회한다
                    - 대분류를 기준으로 조회하면 그 아래 중분류의 부품도 함께 조회한다
                    """
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "400",
            description = """
                    - INVALID_INPUT_VALUE: 잘못된 입력 값 (형식, 길이, 페이지 번호, 페이지 크기)
                    - SORT_NOT_ALLOWED: 지원하지 않는 정렬 필드 또는 형식
                    - ITEM_SEARCH_ROOT_NOT_TOP_LEVEL: 대분류 ID에 중분류를 지정
                    - ITEM_SEARCH_CATEGORY_MISMATCH: 분류가 지정한 대분류에 속하지 않음
                    """
    )
    @ApiResponse(
            responseCode = "404",
            description = "CATEGORY_NOT_FOUND: 대분류 또는 분류 없음"
    )
    @AllRoles
    @GetMapping
    public ErpResponse<PageResponse<ItemSummaryResponse>> getItems(
            @ParameterObject @Valid @ModelAttribute ItemSearchRequest request) {
        return ErpResponse.ok(itemService.getItems(request));
    }

    @Operation(
            summary = "부품 상세 조회",
            description = "허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF"
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "400",
            description = "INVALID_INPUT_VALUE: 부품 ID가 숫자가 아님"
    )
    @ApiResponse(
            responseCode = "404",
            description = "ITEM_NOT_FOUND: 부품 없음"
    )
    @AllRoles
    @GetMapping("/{itemId}")
    public ErpResponse<ItemResponse> getItem(
            @Parameter(description = "부품 ID", example = "1")
            @PathVariable Long itemId) {
        return ErpResponse.ok(itemService.getItem(itemId));
    }

    @Operation(
            summary = "부품 등록",
            description = """
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF
                    - 부품 코드는 반드시 입력하며 서버가 자동으로 만들지 않는다
                    - 부품은 중분류 또는 중분류가 없는 대분류에만 등록할 수 있다
                    - 등록한 부품은 활성 상태다
                    """
    )
    @ApiResponse(responseCode = "201", description = "등록 성공")
    @ApiResponse(
            responseCode = "400",
            description = """
                    - INVALID_INPUT_VALUE: 잘못된 입력 값 (형식, 길이, 필수 값)
                    - ITEM_CATEGORY_NOT_LEAF: 중분류가 있는 대분류에 등록
                    """
    )
    @ApiResponse(
            responseCode = "404",
            description = "CATEGORY_NOT_FOUND: 분류 없음"
    )
    @ApiResponse(
            responseCode = "409",
            description = "ITEM_SKU_DUPLICATE: 부품 코드 중복"
    )
    @HqRoles
    @PostMapping
    public ErpResponse<ItemSummaryResponse> createItem(@RequestBody @Valid ItemCreateRequest request) {
        return ErpResponse.created(itemService.createItem(request));
    }

    @Operation(
            summary = "부품 수정",
            description = """
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF
                    - 부품 코드와 활성 여부는 수정할 수 없다
                    - 요청 값으로 전체를 교체하므로 설명을 생략하면 null이 된다
                    - 부품은 중분류 또는 중분류가 없는 대분류로만 옮길 수 있다
                    """
    )
    @ApiResponse(responseCode = "200", description = "수정 성공")
    @ApiResponse(
            responseCode = "400",
            description = """
                    - INVALID_INPUT_VALUE: 잘못된 입력 값 (형식, 길이, 필수 값)
                    - ITEM_CATEGORY_NOT_LEAF: 중분류가 있는 대분류로 지정
                    """
    )
    @ApiResponse(
            responseCode = "404",
            description = """
                    - ITEM_NOT_FOUND: 부품 없음
                    - CATEGORY_NOT_FOUND: 분류 없음
                    """
    )
    @HqRoles
    @PutMapping("/{itemId}")
    public ErpResponse<ItemSummaryResponse> updateItem(
            @Parameter(description = "부품 ID", example = "1")
            @PathVariable Long itemId,
            @RequestBody @Valid ItemUpdateRequest request) {
        return ErpResponse.ok(itemService.updateItem(itemId, request));
    }

    @Operation(
            summary = "부품 활성 상태 변경",
            description = """
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF
                    - 현재와 같은 상태로 변경해도 성공으로 응답한다
                    """
    )
    @ApiResponse(responseCode = "200", description = "수정 성공")
    @ApiResponse(
            responseCode = "400",
            description = "INVALID_INPUT_VALUE: 활성 여부 누락 또는 잘못된 형식"
    )
    @ApiResponse(
            responseCode = "404",
            description = "ITEM_NOT_FOUND: 부품 없음"
    )
    @HqRoles
    @PatchMapping("/{itemId}/status")
    public ErpResponse<ItemSummaryResponse> changeItemStatus(
            @Parameter(description = "부품 ID", example = "1")
            @PathVariable Long itemId,
            @RequestBody @Valid ItemStatusUpdateRequest request) {
        return ErpResponse.ok(itemService.changeItemStatus(itemId, request));
    }
}
