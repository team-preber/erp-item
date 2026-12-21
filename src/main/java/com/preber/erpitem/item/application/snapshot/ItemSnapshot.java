package com.preber.erpitem.item.application.snapshot;

import com.preber.erpitem.item.domain.model.Item;

public record ItemSnapshot(long itemId, String itemName, long safetyQuantity,
                           boolean active, long sourceVersion) {

    public static ItemSnapshot from(Item item) {
        return new ItemSnapshot(item.getId(), item.getName(), item.getSafetyQuantity(),
                item.isActive(), item.getSnapshotVersion());
    }
}
