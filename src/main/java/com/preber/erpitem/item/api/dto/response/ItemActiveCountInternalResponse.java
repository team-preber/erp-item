package com.preber.erpitem.item.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "활성 부품 수")
public record ItemActiveCountInternalResponse(
        @Schema(description = "활성 부품 수 (재고 등록 여부와 무관한 부품 마스터 기준)", example = "40")
        long activeCount
) {

    public static ItemActiveCountInternalResponse of(long activeCount) {
        return new ItemActiveCountInternalResponse(activeCount);
    }
}
