package com.preber.erpitem.category.api.dto.response;

import com.preber.erpitem.category.domain.model.Category;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "분류 목록 항목")
public record CategorySummaryResponse(
        @Schema(description = "분류 ID", example = "1")
        Long id,

        @Schema(description = "분류명", example = "엔진")
        String name,

        @Schema(description = "상위 분류 ID (대분류면 null)", example = "1", nullable = true)
        Long parentCategoryId,

        @Schema(description = "하위 분류 존재 여부", example = "true")
        boolean hasChildren
) {

    public static CategorySummaryResponse of(Category category, boolean hasChildren) {
        return new CategorySummaryResponse(
                category.getId(),
                category.getName(),
                category.getParentCategoryId(),
                hasChildren);
    }
}
