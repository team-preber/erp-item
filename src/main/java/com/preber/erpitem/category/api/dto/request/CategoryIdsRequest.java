package com.preber.erpitem.category.api.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

@Schema(description = "내부 분류 ID 목록 조회 조건")
public record CategoryIdsRequest(
        @Schema(description = "분류 ID 목록 (반복 쿼리, 양수 1개 이상, 중복 ID는 한 번만 반환)", example = "[1, 2]")
        @NotEmpty(message = "분류 ID를 하나 이상 입력해 주세요.")
        List<@NotNull(message = "분류 ID를 입력해 주세요.") @Positive(message = "분류 ID는 양수여야 합니다.") Long> categoryIds,

        @Schema(description = "true면 요청한 분류 다음에 바로 아래 하위 분류를 ID 순서로 붙인다 (기본 false)", example = "false")
        Boolean includeChildren
) {
}
