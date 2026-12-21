package com.preber.erpitem.item.api.controller;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.item.api.dto.request.ItemBatchRequest;
import com.preber.erpitem.item.api.dto.request.ItemInternalSearchRequest;
import com.preber.erpitem.item.api.dto.response.ItemActiveCountInternalResponse;
import com.preber.erpitem.item.api.dto.response.ItemInternalResponse;
import com.preber.erpitem.item.api.dto.response.ItemInternalSearchResponse;
import com.preber.erpitem.item.application.service.ItemService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 다른 서비스가 호출하는 부품 내부 API. Gateway로 외부에 열지 않는다.
 * 호출 서비스가 요청 사용자의 토큰을 전달하므로 모든 역할에 열고, 명세에 없는 역할만 막는다.
 */
@Tag(name = "부품 (내부)", description = "서비스 간 부품 조회 API")
@ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 토큰 없음, 만료, 위조")
@ApiResponse(responseCode = "403", description = "ACCESS_DENIED: 허용 권한에 없는 역할")
@RestController
@RequestMapping("/internal/v1/items")
@RequiredArgsConstructor
public class ItemInternalController {

    private final ItemService itemService;

    @Operation(
            summary = "부품 검색",
            description = """
                    - 호출 서비스: Inventory (창고별 부품 선택 목록)
                    - 인증: 호출 서비스가 전달한 사용자 액세스 토큰
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF
                    - 활성 부품만 부품 코드 오름차순으로 반환한다
                    - 호출 서비스가 재고 기준으로 정렬하고 나누므로 페이지 없이 조건에 맞는 부품 전체를 반환한다
                    - 분류 조건은 공개 부품 목록과 같다
                    """
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "400",
            description = """
                    - INVALID_INPUT_VALUE: 잘못된 입력 값 (검색어 길이, 분류 ID)
                    - ITEM_SEARCH_ROOT_NOT_TOP_LEVEL: 대분류 ID에 중분류를 지정
                    - ITEM_SEARCH_CATEGORY_MISMATCH: 분류가 지정한 대분류에 속하지 않음
                    """
    )
    @ApiResponse(responseCode = "404", description = "CATEGORY_NOT_FOUND: 대분류 또는 분류 없음")
    @AllRoles
    @GetMapping
    public ErpResponse<List<ItemInternalSearchResponse>> searchItems(
            @ParameterObject @Valid @ModelAttribute ItemInternalSearchRequest request) {
        return ErpResponse.ok(itemService.searchActiveItems(request));
    }

    @Operation(
            summary = "부품 일괄 조회",
            description = """
                    - 호출 서비스: Inventory (재고 화면의 부품 정보), Procurement (발주 라인 스냅샷)
                    - 인증: 호출 서비스가 전달한 사용자 액세스 토큰
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF
                    - 대량 조회를 위해 ID 목록을 본문으로 받는다. 조회만 하므로 실패하면 다시 보내도 된다
                    - 찾은 부품만 요청한 ID 순서로 반환한다. 없는 ID는 결과에서 빠지고 오류로 만들지 않는다
                    - 중복 ID는 한 번만 담는다
                    - 비활성 부품도 반환한다. 활성 여부 검증은 호출 서비스가 한다
                    """
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @ApiResponse(
            responseCode = "400",
            description = "INVALID_INPUT_VALUE: ID 목록 누락, 비어 있음, 양수가 아니거나 null인 ID"
    )
    @AllRoles
    @PostMapping("/batch")
    public ErpResponse<List<ItemInternalResponse>> getItems(@RequestBody @Valid ItemBatchRequest request) {
        return ErpResponse.ok(itemService.getItemsByIds(request.itemIds()));
    }

    @Operation(
            summary = "활성 부품 수 조회",
            description = """
                    - 호출 서비스: Inventory (본사 대시보드 KPI)
                    - 인증: 호출 서비스가 전달한 사용자 액세스 토큰
                    - 허용 권한: ADMIN, HQ_MANAGER, HQ_STAFF, BRANCH_MANAGER, BRANCH_STAFF
                    - 재고 등록 여부와 관계없이 부품 마스터의 활성 부품 수를 센다
                    """
    )
    @ApiResponse(responseCode = "200", description = "조회 성공")
    @AllRoles
    @GetMapping("/active-count")
    public ErpResponse<ItemActiveCountInternalResponse> countActiveItems() {
        return ErpResponse.ok(itemService.countActiveItems());
    }
}
