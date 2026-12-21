package com.preber.erpitem.item.api.controller;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.item.application.snapshot.ItemSnapshotFullSyncService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 부품 스냅샷", description = "재고 서비스의 부품 조회 정보 동기화")
@RestController
@RequestMapping("/api/v1/admin/item-snapshots")
@RequiredArgsConstructor
public class AdminItemSnapshotController {

    private final ItemSnapshotFullSyncService itemSnapshotFullSyncService;

    @Operation(summary = "부품 스냅샷 전체 동기화", description = "관리자가 비활성 부품을 포함한 전체 부품의 최신 정보를 재고 서비스에 동기화한다. 최초 적재와 동기화 실패 후 복구에 쓴다.")
    @ApiResponse(responseCode = "200", description = "동기화 성공")
    @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 토큰 없음, 만료, 위조")
    @ApiResponse(responseCode = "403", description = "ACCESS_DENIED: 관리자 권한 없음")
    @ApiResponse(responseCode = "503", description = "INVENTORY_SERVICE_UNAVAILABLE: 재고 서비스 동기화 실패")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/sync")
    public ErpResponse<Long> syncAll() {
        return ErpResponse.ok(itemSnapshotFullSyncService.syncAll());
    }
}
