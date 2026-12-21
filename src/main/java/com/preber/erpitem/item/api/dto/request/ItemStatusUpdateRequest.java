package com.preber.erpitem.item.api.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "부품 활성 상태 변경 요청")
public record ItemStatusUpdateRequest(
        @Schema(description = "활성 여부", example = "false")
        @NotNull(message = "활성 여부를 입력해 주세요.")
        Boolean active
) {
}
