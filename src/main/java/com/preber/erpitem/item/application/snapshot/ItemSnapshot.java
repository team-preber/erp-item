package com.preber.erpitem.item.application.snapshot;

import com.preber.erpitem.item.domain.model.Item;

/**
 * Inventory에 보내는 부품 스냅샷. 부품 코드와 분류 ID는 Inventory가 여러 부품을 거르는 데 쓴다.
 * 분류 계층(상위 분류)은 부품 버전으로 따라오지 않으므로 담지 않는다. Inventory가 필요할 때 Item에서 조회한다.
 */
public record ItemSnapshot(long itemId, String sku, String itemName, long categoryId,
                           long safetyQuantity, boolean active, long sourceVersion) {

    public static ItemSnapshot from(Item item) {
        return new ItemSnapshot(item.getId(), item.getSku(), item.getName(), item.getCategory().getId(),
                item.getSafetyQuantity(), item.isActive(), item.getSnapshotVersion());
    }
}
