package com.preber.erpitem.item.api.dto.response;

import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "부품 상세")
public record ItemResponse(
        @Schema(description = "부품 ID", example = "1")
        Long id,

        @Schema(description = "부품 코드", example = "EN-FLT-001")
        String sku,

        @Schema(description = "부품명", example = "오일필터")
        String name,

        @Schema(description = "분류 ID", example = "2")
        Long categoryId,

        @Schema(description = "분류 경로 (대분류부터 소속 분류까지의 이름)", example = "[\"엔진\", \"필터\"]")
        List<String> categoryPath,

        @Schema(description = "설명", example = "엔진오일 교환 시 함께 교체", nullable = true)
        String description,

        @Schema(description = "단위 (EA: 개, SET: 세트, BOX: 박스, L: 리터, KG: 킬로그램, M: 미터)", example = "EA")
        ItemUnit unit,

        @Schema(description = "안전재고 (단위 기준 수량)", example = "10")
        long safetyQuantity,

        @Schema(description = "단가 (원)", example = "12000")
        long unitPrice,

        @Schema(description = "활성 여부", example = "true")
        boolean active,

        @Schema(description = "등록 일시 (RFC 3339, 서울 시간대 +09:00)", example = "2026-12-10T14:30:00+09:00")
        Instant createdAt,

        @Schema(description = "수정 일시 (RFC 3339, 서울 시간대 +09:00)", example = "2026-12-10T14:30:00+09:00")
        Instant updatedAt
) {

    public static ItemResponse from(Item item) {
        return new ItemResponse(
                item.getId(),
                item.getSku(),
                item.getName(),
                item.getCategory().getId(),
                item.getCategory().getPathNames(),
                item.getDescription(),
                item.getUnit(),
                item.getSafetyQuantity(),
                item.getUnitPrice(),
                item.isActive(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
