package com.preber.erpitem.item.api.dto.request;

import com.preber.erpitem.item.domain.model.ItemUnit;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

@Schema(description = "부품 등록 요청")
public record ItemCreateRequest(
        @Schema(description = "부품 코드 (영문 대문자, 숫자, 하이픈, 등록 후 수정 불가)", example = "EN-FLT-001")
        @NotBlank(message = "부품 코드를 입력해 주세요.")
        @Size(max = 20, message = "부품 코드는 20자 이하여야 합니다.")
        @Pattern(regexp = "^[A-Z0-9-]*$", message = "부품 코드는 영문 대문자, 숫자, 하이픈만 사용할 수 있습니다.")
        String sku,

        @Schema(description = "부품명 (앞뒤 공백 제거 후 1~100자)", example = "오일필터")
        @NotBlank(message = "부품명을 입력해 주세요.")
        @Size(max = 100, message = "부품명은 100자 이하여야 합니다.")
        String name,

        @Schema(description = "분류 ID (중분류 또는 중분류가 없는 대분류)", example = "2")
        @NotNull(message = "분류를 선택해 주세요.")
        @Positive(message = "분류 ID는 양수여야 합니다.")
        Long categoryId,

        @Schema(description = "설명", example = "엔진오일 교환 시 함께 교체", nullable = true)
        @Size(max = 500, message = "설명은 500자 이하여야 합니다.")
        String description,

        @Schema(description = "단위 (EA: 개, SET: 세트, BOX: 박스, L: 리터, KG: 킬로그램, M: 미터)", example = "EA")
        @NotNull(message = "단위를 선택해 주세요.")
        ItemUnit unit,

        @Schema(description = "안전재고 (단위 기준 수량)", example = "10")
        @NotNull(message = "안전재고를 입력해 주세요.")
        @PositiveOrZero(message = "안전재고는 0 이상이어야 합니다.")
        Long safetyQuantity,

        @Schema(description = "단가 (원, VAT 별도, 정수 17자리 이하)", example = "12000")
        @NotNull(message = "단가를 입력해 주세요.")
        @PositiveOrZero(message = "단가는 0 이상이어야 합니다.")
        @Max(value = 99_999_999_999_999_999L, message = "단가는 정수 17자리 이하여야 합니다.")
        Long unitPrice
) {

    // 부품명은 앞뒤 공백을 지운 값으로 검증하고 저장한다.
    public ItemCreateRequest {
        name = name == null ? null : name.strip();
    }
}
