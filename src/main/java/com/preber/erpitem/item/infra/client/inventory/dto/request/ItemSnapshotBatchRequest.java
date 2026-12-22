package com.preber.erpitem.item.infra.client.inventory.dto.request;

import com.preber.erpitem.item.application.snapshot.ItemSnapshot;
import java.util.List;

public record ItemSnapshotBatchRequest(List<ItemSnapshot> items) {
}
