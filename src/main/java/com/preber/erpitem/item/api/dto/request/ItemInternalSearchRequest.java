package com.preber.erpitem.item.api.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "내부 부품 검색 조건")
public record ItemInternalSearchRequest(
        @Schema(description = "검색어 (부품명, 부품 코드 부분 일치, 대소문자 무시, 생략 시 전체)", example = "필터")
        @Size(max = 100, message = "검색어는 100자 이하여야 합니다.")
        String keyword,

        @Schema(description = "대분류 ID (대분류만 지정 가능, 하위 중분류의 부품 포함)", example = "1")
        @Positive(message = "대분류 ID는 양수여야 합니다.")
        Long rootCategoryId,

        @Schema(description = "분류 ID (대분류면 하위 중분류의 부품 포함)", example = "2")
        @Positive(message = "분류 ID는 양수여야 합니다.")
        Long categoryId
) {
}
