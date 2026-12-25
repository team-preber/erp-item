package com.preber.erpitem.item.application.event;

import com.preber.erpitem.item.domain.model.Item;

/**
 * 부품 이벤트의 내용. 변경분이 아니라 변경 후 전체 값이며, 부품 ID와 버전은 Envelope에 담는다.
 * 분류 계층(상위 분류)은 부품 버전으로 따라오지 않으므로 담지 않는다.
 */
public record ItemEventPayload(String sku, String itemName, long categoryId, long safetyQuantity, boolean active) {

    public static ItemEventPayload from(Item item) {
        return new ItemEventPayload(item.getSku(), item.getName(), item.getCategory().getId(),
                item.getSafetyQuantity(), item.isActive());
    }
}
