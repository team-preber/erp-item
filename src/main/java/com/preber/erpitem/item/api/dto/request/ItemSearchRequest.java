package com.preber.erpitem.item.api.dto.request;

import com.preber.erpitem.item.domain.model.ItemUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Schema(description = "부품 목록 검색 조건")
public record ItemSearchRequest(
        @Schema(description = "검색어 (부품명, 부품 코드 부분 일치, 대소문자 무시, 생략 시 전체)", example = "필터")
        @Size(max = 100, message = "검색어는 100자 이하여야 합니다.")
        String keyword,

        @Schema(description = "대분류 ID (대분류만 지정 가능, 하위 중분류의 부품 포함)", example = "1")
        @Positive(message = "대분류 ID는 양수여야 합니다.")
        Long rootCategoryId,

        @Schema(description = "분류 ID (대분류면 하위 중분류의 부품 포함)", example = "2")
        @Positive(message = "분류 ID는 양수여야 합니다.")
        Long categoryId,

        @Schema(description = "활성 여부 (생략 시 전체)", example = "true")
        Boolean active,

        @Schema(description = "단위 (생략 시 전체)", example = "EA")
        ItemUnit unit,

        @Schema(description = "페이지 번호 (0부터 시작, 생략 시 0)", example = "0")
        @PositiveOrZero(message = "페이지 번호는 0 이상이어야 합니다.")
        Integer page,

        @Schema(description = "페이지 크기 (1~50, 생략 시 10)", example = "10")
        @Positive(message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 50, message = "페이지 크기는 50 이하여야 합니다.")
        Integer size,

        @Schema(description = """
                정렬 조건 (`필드,asc|desc`, 생략 시 `name,asc`, 정렬 조건은 하나만 지정)
                - 허용 필드: name, sku, categoryName, unit, safetyQuantity, active, createdAt, updatedAt, unitPrice
                """, example = "name,asc")
        @Size(max = 50, message = "정렬 조건은 50자 이하여야 합니다.")
        String sort
) {
}
