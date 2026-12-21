package com.preber.erpitem.item.infra.client.inventory;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.item.application.snapshot.ItemSnapshot;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "erp-inventory-item-snapshot", url = "${erp.clients.inventory.url}", path = "/internal/v1/item-snapshots")
public interface ItemSnapshotClient {

    @PostMapping("/batch")
    ErpResponse<Long> sync(@RequestBody BatchRequest request);

    record BatchRequest(List<ItemSnapshot> items) {
    }
}
