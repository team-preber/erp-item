package com.preber.erpitem.item.application.snapshot;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.item.domain.model.Item;
import com.preber.erpitem.item.exception.ItemErrorCode;
import com.preber.erpitem.item.exception.ItemException;
import com.preber.erpitem.item.infra.client.inventory.ItemSnapshotClient;
import com.preber.erpitem.item.infra.client.inventory.dto.request.ItemSnapshotBatchRequest;
import feign.FeignException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 재고 서비스의 부품 스냅샷을 동기 호출로 맞춘다. 실패하면 예외를 던져 호출한 부품 변경 트랜잭션을 롤백한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ItemSnapshotSyncService {

    private final ItemSnapshotClient itemSnapshotClient;

    // 부품 변경 트랜잭션 안에서 부른다. 버전이 반영되도록 flush한 뒤 호출해야 한다.
    public void syncChanged(Item item) {
        sync(List.of(ItemSnapshot.from(item)));
    }

    public void sync(List<ItemSnapshot> items) {
        ErpResponse<Long> response;
        try {
            response = itemSnapshotClient.sync(new ItemSnapshotBatchRequest(items));
        } catch (FeignException exception) {
            log.warn("Inventory 스냅샷 동기화 호출 실패: status={}, size={}", exception.status(), items.size(), exception);
            throw new ItemException(ItemErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
        }
        if (response == null || response.getStatus() != 200 || response.getData() == null
                || response.getData() != items.size()) {
            log.warn("Inventory 스냅샷 동기화 응답 이상: size={}", items.size());
            throw new ItemException(ItemErrorCode.INVENTORY_SERVICE_UNAVAILABLE);
        }
    }
}
