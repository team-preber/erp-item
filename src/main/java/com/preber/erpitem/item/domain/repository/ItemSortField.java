package com.preber.erpitem.item.domain.repository;

import com.preber.erpcommon.web.request.SortField;
import lombok.RequiredArgsConstructor;

/**
 * 부품 목록 검색의 정렬 허용 필드. sort 파라미터에 쓰는 정렬 키만 정하고, 정렬식은 ItemRepositoryImpl이 QueryDSL로 만든다.
 * 필드를 추가하면 ItemRepositoryImpl의 switch에 정렬식을 추가해야 컴파일된다.
 */
@RequiredArgsConstructor
public enum ItemSortField implements SortField {
    NAME("name"),
    SKU("sku"),
    CATEGORY_NAME("categoryName"),
    UNIT("unit"),
    SAFETY_QUANTITY("safetyQuantity"),
    ACTIVE("active"),
    CREATED_AT("createdAt"),
    UPDATED_AT("updatedAt"),
    UNIT_PRICE("unitPrice");

    private final String sortKey;

    @Override
    public String sortKey() {
        return sortKey;
    }
}
