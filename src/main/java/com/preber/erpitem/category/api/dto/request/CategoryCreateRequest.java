package com.preber.erpitem.category.api.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "분류 등록 요청")
public record CategoryCreateRequest(
        @Schema(description = "분류 코드 (등록 후 수정 불가)", example = "ENG")
        @NotBlank(message = "분류 코드를 입력해 주세요.")
        @Size(max = 30, message = "분류 코드는 30자 이하여야 합니다.")
        String code,

        @Schema(description = "분류명", example = "엔진")
        @NotBlank(message = "분류명을 입력해 주세요.")
        @Size(max = 100, message = "분류명은 100자 이하여야 합니다.")
        String name,

        @Schema(description = "상위 분류 ID (생략 또는 null이면 대분류로 등록, 대분류만 지정 가능)", example = "1", nullable = true)
        @Positive(message = "상위 분류 ID는 양수여야 합니다.")
        Long parentCategoryId
) {
}
