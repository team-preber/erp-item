package com.preber.erpitem.category.api.dto.response;

import com.preber.erpitem.category.domain.model.Category;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "내부 분류 정보")
public record CategoryInternalResponse(
        @Schema(description = "분류 ID", example = "2")
        Long id,

        @Schema(description = "분류 코드", example = "ENG-FLT")
        String code,

        @Schema(description = "분류명", example = "필터")
        String name,

        @Schema(description = "상위 분류 ID (대분류면 null)", example = "1", nullable = true)
        Long parentCategoryId
) {

    public static CategoryInternalResponse from(Category category) {
        return new CategoryInternalResponse(
                category.getId(),
                category.getCode(),
                category.getName(),
                category.getParentCategoryId());
    }
}
