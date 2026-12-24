package com.preber.erpitem.item.exception;

import com.preber.erpcommon.web.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ItemErrorCode implements ErrorCode {
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "부품을 찾을 수 없습니다."),
    ITEM_SKU_DUPLICATE(HttpStatus.CONFLICT, "ITEM_SKU_DUPLICATE", "이미 사용 중인 부품 코드입니다."),
    ITEM_CATEGORY_NOT_LEAF(HttpStatus.BAD_REQUEST, "ITEM_CATEGORY_NOT_LEAF", "하위 분류가 있는 분류에는 부품을 등록할 수 없습니다."),
    ITEM_SEARCH_CATEGORY_MISMATCH(HttpStatus.BAD_REQUEST, "ITEM_SEARCH_CATEGORY_MISMATCH", "선택한 분류가 대분류에 속하지 않습니다."),
    ITEM_SEARCH_ROOT_NOT_TOP_LEVEL(HttpStatus.BAD_REQUEST, "ITEM_SEARCH_ROOT_NOT_TOP_LEVEL", "대분류 필터에는 최상위 분류만 지정할 수 있습니다."),
    INVENTORY_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "INVENTORY_SERVICE_UNAVAILABLE", "부품 정보를 재고 서비스에 동기화하지 못했습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
