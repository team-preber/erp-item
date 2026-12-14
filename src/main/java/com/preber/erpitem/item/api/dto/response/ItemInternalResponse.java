package com.preber.erpitem.item.api.dto.response;

import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.domain.model.ItemUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * 다른 서비스에 주는 부품 정보. Inventory의 재고 화면과 Procurement의 발주 라인 스냅샷에 쓰는 값만 담는다.
 * 외부 화면 응답이 바뀌어도 서비스 간 계약이 함께 바뀌지 않도록 외부 상세(ItemResponse)와 따로 둔다.
 */
@Schema(description = "내부 부품 정보")
public record ItemInternalResponse(
        @Schema(description = "부품 ID", example = "1")
        Long id,

        @Schema(description = "부품 코드", example = "EN-FLT-001")
        String sku,

        @Schema(description = "부품명", example = "오일필터")
        String name,

        @Schema(description = "분류 경로 (대분류부터 소속 분류까지의 이름)", example = "[\"엔진\", \"필터\"]")
        List<String> categoryPath,

        @Schema(description = "바코드", example = "8801234567890", nullable = true)
        String barcode,

        @Schema(description = "단위 (EA: 개, SET: 세트, BOX: 박스, L: 리터, KG: 킬로그램, M: 미터)", example = "EA")
        ItemUnit unit,

        @Schema(description = "안전재고 (단위 기준 수량, 모든 창고 공통)", example = "10")
        long safetyQuantity,

        @Schema(description = "단가 (원)", example = "12000")
        long unitPrice,

        @Schema(description = "활성 여부", example = "true")
        boolean active
) {

    public static ItemInternalResponse from(Item item) {
        return new ItemInternalResponse(
                item.getId(),
                item.getSku(),
                item.getName(),
                item.getCategory().getPathNames(),
                item.getBarcode(),
                item.getUnit(),
                item.getSafetyQuantity(),
                item.getUnitPrice(),
                item.isActive());
    }
}
