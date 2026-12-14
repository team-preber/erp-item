package com.preber.erpitem.item.api.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

@Schema(description = "내부 부품 일괄 조회 요청")
public record ItemBatchRequest(
        @Schema(description = "부품 ID 목록 (양수 1개 이상, 중복 ID는 한 번만 반환)", example = "[214, 215]")
        @NotEmpty(message = "부품 ID를 하나 이상 입력해 주세요.")
        List<@NotNull(message = "부품 ID를 입력해 주세요.") @Positive(message = "부품 ID는 양수여야 합니다.") Long> itemIds
) {
}
