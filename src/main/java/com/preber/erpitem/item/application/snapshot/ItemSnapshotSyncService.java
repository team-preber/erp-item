package com.preber.erpitem.item.application.snapshot;

import com.preber.erpcommon.web.response.ErpResponse;
import com.preber.erpitem.item.exception.ItemErrorCode;
import com.preber.erpitem.item.exception.ItemException;
import com.preber.erpitem.item.infra.client.inventory.ItemSnapshotClient;
import com.preber.erpitem.item.infra.client.inventory.dto.request.ItemSnapshotBatchRequest;
import feign.FeignException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 재고 서비스의 부품 스냅샷을 동기 호출로 맞춘다. 부품 변경은 커밋 후 같은 스레드에서 보내고,
 * 실패해도 부품 변경은 유지한 채 로그만 남긴다. 어긋난 스냅샷은 전체 동기화로 복구한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ItemSnapshotSyncService {

    private final ItemSnapshotClient itemSnapshotClient;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void syncChanged(ItemSnapshotChangedEvent event) {
        try {
            sync(List.of(event.snapshot()));
        } catch (ItemException exception) {
            // 커밋 뒤라 예외를 던지면 저장된 변경에 실패 응답만 나간다. 따라서 잡아서 로그로 남긴다.
            log.error("부품 스냅샷 동기화 실패, 전체 동기화로 복구 필요: itemId={}, version={}",
                    event.snapshot().itemId(), event.snapshot().sourceVersion());
        }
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
